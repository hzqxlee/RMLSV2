package com.rms.procurement.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.procurement.entity.PurchaseApproval;
import com.rms.procurement.entity.PurchaseRequest;
import com.rms.procurement.entity.PurchaseRequestItem;
import com.rms.procurement.mapper.PurchaseApprovalMapper;
import com.rms.procurement.mapper.PurchaseItemMapper;
import com.rms.procurement.mapper.PurchaseRequestMapper;
import lombok.Data;
import com.rms.procurement.service.Kuaidi100Service;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@RestController
@RequestMapping("/purchase-requests")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ProcurementController {

    private final PurchaseRequestMapper reqMapper;
    private final PurchaseItemMapper itemMapper;
    private final PurchaseApprovalMapper approvalMapper;
    private final Kuaidi100Service kuaidi100Service;
    private static final AtomicInteger SEQ = new AtomicInteger(100);

    @Data public static class RequestDetail {
        private PurchaseRequest request;
        private List<PurchaseRequestItem> items;
        private List<PurchaseApproval> approvals;
    }

    @GetMapping
    public R<PageResult<PurchaseRequest>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LambdaQueryWrapper<PurchaseRequest> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(PurchaseRequest::getStatus, status);
        if (StringUtils.hasText(priority)) qw.eq(PurchaseRequest::getPriority, priority);
        if (StringUtils.hasText(keyword)) qw.and(w -> w.like(PurchaseRequest::getRequestNo, keyword).or().like(PurchaseRequest::getReason, keyword));
        qw.orderByDesc(PurchaseRequest::getId);
        Page<PurchaseRequest> p = reqMapper.selectPage(new Page<>(page, size), qw);
        return R.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @GetMapping("/{id}")
    public R<RequestDetail> detail(@PathVariable Long id) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        RequestDetail d = new RequestDetail();
        d.setRequest(req);
        LambdaQueryWrapper<PurchaseRequestItem> iq = new LambdaQueryWrapper<>();
        iq.eq(PurchaseRequestItem::getRequestId, id).orderByAsc(PurchaseRequestItem::getSortNo);
        d.setItems(itemMapper.selectList(iq));
        LambdaQueryWrapper<PurchaseApproval> aq = new LambdaQueryWrapper<>();
        aq.eq(PurchaseApproval::getRequestId, id).orderByAsc(PurchaseApproval::getActedAt);
        d.setApprovals(approvalMapper.selectList(aq));
        return R.ok(d);
    }

    @Transactional
    @PostMapping
    public R<Long> create(@RequestBody Map<String, Object> body) {
        PurchaseRequest req = new PurchaseRequest();
        req.setApplicantId(body.get("applicantId") == null ? 3L : Long.valueOf(body.get("applicantId").toString()));
        req.setApplicantName((String) body.getOrDefault("applicantName", "张工"));
        req.setTaskId(body.get("taskId") == null ? null : Long.valueOf(body.get("taskId").toString()));
        req.setReqType((String) body.getOrDefault("reqType", "PARTS"));
        req.setPriority((String) body.getOrDefault("priority", "NORMAL"));
        req.setReason((String) body.get("reason"));
        req.setStatus("PENDING_REVIEW");
        req.setRequestNo("PR-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMM")) + "-" + String.format("%03d", SEQ.getAndIncrement()));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) body.getOrDefault("items", List.of());
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> i : items) {
            BigDecimal qty = new BigDecimal(i.getOrDefault("qty", "1").toString());
            BigDecimal price = new BigDecimal(i.getOrDefault("estUnitPrice", "0").toString());
            total = total.add(qty.multiply(price));
        }
        req.setTotalEstimated(total);
        reqMapper.insert(req);

        int sort = 1;
        for (Map<String, Object> i : items) {
            PurchaseRequestItem it = new PurchaseRequestItem();
            it.setRequestId(req.getId());
            it.setSortNo(sort++);
            it.setName((String) i.get("name"));
            it.setSpec((String) i.get("spec"));
            it.setQty(new BigDecimal(i.getOrDefault("qty", "1").toString()));
            it.setUnit((String) i.getOrDefault("unit", "个"));
            it.setEstUnitPrice(new BigDecimal(i.getOrDefault("estUnitPrice", "0").toString()));
            it.setSourcePlatform((String) i.get("sourcePlatform"));
            it.setSourceUrl((String) i.get("sourceUrl"));
            it.setSourceTitle((String) i.get("sourceTitle"));
            it.setSellerName((String) i.get("sellerName"));
            it.setSellerRating((String) i.get("sellerRating"));
            itemMapper.insert(it);
        }

        PurchaseApproval log = new PurchaseApproval();
        log.setRequestId(req.getId());
        log.setActorName(req.getApplicantName()); log.setActorRole("ENGINEER");
        log.setAction("SUBMIT"); log.setComment("提交采购申请");
        approvalMapper.insert(log);

        return R.ok(req.getId());
    }

    @Transactional
    @PostMapping("/{id}/review")
    @RequireRole({Roles.BOSS})
    public R<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (!"PENDING_REVIEW".equals(req.getStatus()))
            throw BizException.of(400, "只有待审核状态可审核（当前：" + req.getStatus() + "）");
        String comment = (String) body.getOrDefault("comment", "");
        req.setStatus("PENDING_APPROVAL");
        req.setReviewComment(comment);
        req.setReviewedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "李后勤", "STAFF", "REVIEW", comment);
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/approve")
    @RequireRole({Roles.BOSS})
    public R<Void> approve(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (!"PENDING_APPROVAL".equals(req.getStatus()))
            throw BizException.of(400, "只有待审批状态可批准（当前：" + req.getStatus() + "）");
        String comment = (String) body.getOrDefault("comment", "");
        req.setStatus("APPROVED");
        req.setApproveComment(comment);
        req.setApprovedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "陈总", "BOSS", "APPROVE", comment);
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/reject")
    @RequireRole({Roles.BOSS})
    public R<Void> reject(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        String cur = req.getStatus();
        if (!"PENDING_REVIEW".equals(cur) && !"PENDING_APPROVAL".equals(cur))
            throw BizException.of(400, "当前状态不可驳回（" + cur + "）");
        String reason = (String) body.getOrDefault("reason", "");
        req.setStatus("REJECTED");
        req.setRejectReason(reason);
        reqMapper.updateById(req);
        logAction(id, "陈总", "BOSS", "REJECT", reason);
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/start-purchase")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> startPurchase(@PathVariable Long id) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (!"APPROVED".equals(req.getStatus()))
            throw BizException.of(400, "只有已批准状态可开始采购（当前：" + req.getStatus() + "）");
        req.setStatus("PURCHASING");
        req.setPurchasedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "李后勤", "STAFF", "PURCHASE", "开始采购");
        return R.ok();
    }

    /** 查询物流进度（代调快递100）。全员可查。 */
    @GetMapping("/{id}/progress")
    public R<Kuaidi100Service.Result> progress(@PathVariable Long id) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (req.getTrackingNo() == null || req.getTrackingNo().isBlank())
            throw BizException.of(400, "尚未录入快递单号");
        return R.ok(kuaidi100Service.query(req.getCourierCompany(), req.getTrackingNo(), req.getReceiverPhone()));
    }

    /** 录入/更新快递单号。采购中(PURCHASING)状态下由后勤或老板录入，所有角色可查看。 */
    @Transactional
    @PostMapping("/{id}/tracking")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> setTracking(@PathVariable Long id, @RequestBody Map<String, String> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (!"PURCHASING".equals(req.getStatus()))
            throw BizException.of(400, "只有采购中状态可录入快递单号（当前：" + req.getStatus() + "）");
        String courier = body.get("courierCompany");
        String trackingNo = body.get("trackingNo");
        String phone = body.get("receiverPhone");
        if (courier == null || courier.isBlank()) throw BizException.of(400, "请选择承运商");
        if (trackingNo == null || trackingNo.isBlank()) throw BizException.of(400, "请填写快递单号");
        if ("shunfeng".equalsIgnoreCase(courier) && (phone == null || phone.isBlank())) {
            throw BizException.of(400, "顺丰单号必须填写收件人手机尾号（至少 4 位）");
        }
        req.setCourierCompany(courier.trim());
        req.setTrackingNo(trackingNo.trim());
        req.setReceiverPhone(phone == null ? null : phone.trim());
        req.setShippedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "李后勤", "STAFF", "SHIP", courier + " · " + trackingNo);
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/stock")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> stock(@PathVariable Long id) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (!"PURCHASING".equals(req.getStatus()))
            throw BizException.of(400, "只有采购中状态可入库（当前：" + req.getStatus() + "）");
        req.setStatus("STOCKED");
        req.setStockedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "李后勤", "STAFF", "STOCK", "已入库");
        return R.ok();
    }

    private void logAction(Long reqId, String name, String role, String action, String comment) {
        PurchaseApproval a = new PurchaseApproval();
        a.setRequestId(reqId); a.setActorName(name); a.setActorRole(role);
        a.setAction(action); a.setComment(comment);
        approvalMapper.insert(a);
    }
}
