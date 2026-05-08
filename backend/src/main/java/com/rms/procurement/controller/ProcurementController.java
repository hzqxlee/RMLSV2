package com.rms.procurement.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.auth.UserPrincipal;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.inventory.entity.Inventory;
import com.rms.inventory.entity.InventoryFlow;
import com.rms.inventory.entity.Parts;
import com.rms.inventory.mapper.InventoryFlowMapper;
import com.rms.inventory.mapper.InventoryMapper;
import com.rms.inventory.mapper.PartsMapper;
import com.rms.procurement.entity.PurchaseApproval;
import com.rms.procurement.entity.PurchaseRequest;
import com.rms.procurement.entity.PurchaseRequestItem;
import com.rms.procurement.mapper.PurchaseApprovalMapper;
import com.rms.procurement.mapper.PurchaseItemMapper;
import com.rms.procurement.mapper.PurchaseRequestMapper;
import com.rms.procurement.service.PurchaseLinkParser;
import lombok.Data;
import com.rms.procurement.service.Kuaidi100Service;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
    private final PurchaseLinkParser linkParser;
    private final PartsMapper partsMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryFlowMapper flowMapper;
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

    @GetMapping("/stats")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Map<String, Object>> stats() {
        List<PurchaseRequest> rows = reqMapper.selectList(new LambdaQueryWrapper<PurchaseRequest>()
                .ne(PurchaseRequest::getStatus, "REJECTED"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pendingReview", countStatus(rows, "PENDING_REVIEW"));
        m.put("pendingApproval", countStatus(rows, "PENDING_APPROVAL"));
        m.put("approved", countStatus(rows, "APPROVED"));
        m.put("purchasing", countStatus(rows, "PURCHASING"));
        m.put("arrived", countStatus(rows, "ARRIVED"));
        m.put("stocked", countStatus(rows, "STOCKED"));
        BigDecimal estimated = sum(rows, PurchaseRequest::getTotalEstimated);
        BigDecimal actual = sum(rows, r -> firstNonNull(r.getTotalActual(), r.getTotalEstimated(), BigDecimal.ZERO));
        BigDecimal paid = sum(rows, PurchaseRequest::getPaidAmount);
        BigDecimal invoice = sum(rows, PurchaseRequest::getInvoiceAmount);
        m.put("totalEstimated", estimated);
        m.put("totalActual", actual);
        m.put("paidAmount", paid);
        m.put("unpaidAmount", actual.subtract(paid).max(BigDecimal.ZERO));
        m.put("invoiceAmount", invoice);
        return R.ok(m);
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

    @PostMapping("/parse-link")
    public R<PurchaseLinkParser.ParsedItem> parseLink(@RequestBody Map<String, String> body) {
        String url = body == null ? null : body.get("url");
        return R.ok(linkParser.parse(url));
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
        if (items.isEmpty()) throw BizException.of(400, "至少需要一条采购明细");
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> i : items) {
            BigDecimal qty = decimal(i.get("qty"), BigDecimal.ONE);
            BigDecimal price = decimal(i.get("estUnitPrice"), BigDecimal.ZERO);
            total = total.add(qty.multiply(price));
        }
        req.setTotalEstimated(total);
        reqMapper.insert(req);

        int sort = 1;
        for (Map<String, Object> i : items) {
            PurchaseRequestItem it = new PurchaseRequestItem();
            it.setRequestId(req.getId());
            it.setSortNo(sort++);
            String name = text(i.get("name"));
            if (!StringUtils.hasText(name)) throw BizException.of(400, "采购明细名称不能为空");
            it.setName(name);
            it.setSpec(text(i.get("spec")));
            it.setQty(decimal(i.get("qty"), BigDecimal.ONE));
            it.setUnit(StringUtils.hasText(text(i.get("unit"))) ? text(i.get("unit")) : "个");
            it.setEstUnitPrice(decimal(i.get("estUnitPrice"), BigDecimal.ZERO));
            it.setSourcePlatform(text(i.get("sourcePlatform")));
            it.setSourceUrl(text(i.get("sourceUrl")));
            it.setSourceTitle(text(i.get("sourceTitle")));
            it.setSourcePrice(decimalOrNull(i.get("sourcePrice")));
            it.setSellerName(text(i.get("sellerName")));
            it.setSellerRating(text(i.get("sellerRating")));
            itemMapper.insert(it);
        }

        PurchaseApproval log = new PurchaseApproval();
        log.setRequestId(req.getId());
        UserPrincipal me = AuthContext.current();
        log.setActorId(me == null ? null : me.id());
        log.setActorName(me == null || !StringUtils.hasText(me.realName()) ? req.getApplicantName() : me.realName());
        log.setActorRole(primaryRole(me, Roles.ENGINEER));
        log.setAction("SUBMIT"); log.setComment("提交采购申请");
        approvalMapper.insert(log);

        return R.ok(req.getId());
    }

    @Transactional
    @PostMapping("/{id}/review")
    @RequireRole({Roles.STAFF})
    public R<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        if (!"PENDING_REVIEW".equals(req.getStatus()))
            throw BizException.of(400, "只有待审核状态可审核（当前：" + req.getStatus() + "）");
        String comment = (String) body.getOrDefault("comment", "");
        req.setStatus("PENDING_APPROVAL");
        req.setReviewComment(comment);
        req.setReviewedBy(currentUserId());
        req.setReviewedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "REVIEW", comment, "李后勤", "STAFF");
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
        req.setApprovedBy(currentUserId());
        req.setApprovedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "APPROVE", comment, "陈总", "BOSS");
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/reject")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> reject(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        String cur = req.getStatus();
        if (!"PENDING_REVIEW".equals(cur) && !"PENDING_APPROVAL".equals(cur))
            throw BizException.of(400, "当前状态不可驳回（" + cur + "）");
        if ("PENDING_REVIEW".equals(cur)) requireRoleIfLoggedIn(Roles.STAFF);
        if ("PENDING_APPROVAL".equals(cur)) requireRoleIfLoggedIn(Roles.BOSS);
        String reason = (String) body.getOrDefault("reason", "");
        req.setStatus("REJECTED");
        req.setRejectReason(reason);
        reqMapper.updateById(req);
        logAction(id, "REJECT", reason, "PENDING_REVIEW".equals(cur) ? "李后勤" : "陈总",
                "PENDING_REVIEW".equals(cur) ? "STAFF" : "BOSS");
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
        req.setPurchasedBy(currentUserId());
        req.setPurchasedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "PURCHASE", "开始采购", "李后勤", "STAFF");
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/payment")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> recordPayment(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        requireStatusIn(req, "PURCHASING", "ARRIVED", "STOCKED");
        BigDecimal amount = decimal(body == null ? null : body.get("paidAmount"), null);
        if (amount == null || amount.signum() <= 0) throw BizException.of(400, "付款金额必须大于 0");
        req.setPaidAmount(amount);
        String paymentMethod = text(body == null ? null : body.get("paymentMethod"));
        req.setPaymentMethod(StringUtils.hasText(paymentMethod) ? paymentMethod : "BANK_TRANSFER");
        req.setPaymentNo(text(body == null ? null : body.get("paymentNo")));
        req.setPaymentRemark(text(body == null ? null : body.get("remark")));
        req.setPaidAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "PAYMENT", "付款 ¥" + amount + " · " + nullToEmpty(req.getPaymentMethod()), "李后勤", "STAFF");
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/invoice")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> recordInvoice(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        requireStatusIn(req, "PURCHASING", "ARRIVED", "STOCKED");
        String invoiceNo = text(body == null ? null : body.get("invoiceNo"));
        if (!StringUtils.hasText(invoiceNo)) throw BizException.of(400, "发票号码不能为空");
        BigDecimal amount = decimal(body == null ? null : body.get("invoiceAmount"),
                firstNonNull(req.getTotalActual(), req.getPaidAmount(), req.getTotalEstimated(), BigDecimal.ZERO));
        if (amount.signum() < 0) throw BizException.of(400, "发票金额不能为负");
        req.setInvoiceNo(invoiceNo);
        req.setInvoiceAmount(amount);
        req.setInvoiceFileUrl(text(body == null ? null : body.get("invoiceFileUrl")));
        req.setInvoicedAt(LocalDateTime.now());
        reqMapper.updateById(req);
        logAction(id, "INVOICE", invoiceNo + " · ¥" + amount, "李后勤", "STAFF");
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/arrival")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> confirmArrival(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        requireStatusIn(req, "PURCHASING");
        applyReceipt(req, id, body);
        req.setStatus("ARRIVED");
        req.setArrivedAt(LocalDateTime.now());
        req.setArrivedRemark(body == null ? null : text(body.get("remark")));
        reqMapper.updateById(req);
        logAction(id, "ARRIVE", StringUtils.hasText(req.getArrivedRemark()) ? req.getArrivedRemark() : "已确认到货", "李后勤", "STAFF");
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
        logAction(id, "SHIP", courier + " · " + trackingNo, "李后勤", "STAFF");
        return R.ok();
    }

    @Transactional
    @PostMapping("/{id}/stock")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> stock(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        PurchaseRequest req = reqMapper.selectById(id);
        if (req == null) throw BizException.of(404, "申请不存在");
        requireStatusIn(req, "PURCHASING", "ARRIVED");
        if ("PURCHASING".equals(req.getStatus())) {
            applyReceipt(req, id, body);
            req.setArrivedAt(LocalDateTime.now());
            req.setArrivedRemark("入库时自动确认到货");
            logAction(id, "ARRIVE", "入库时自动确认到货", "李后勤", "STAFF");
        }
        List<PurchaseRequestItem> items = requestItems(id);
        BigDecimal totalActual = BigDecimal.ZERO;
        for (PurchaseRequestItem item : items) {
            BigDecimal qty = firstNonNull(item.getReceivedQty(), item.getQty(), BigDecimal.ZERO);
            if (qty.signum() <= 0) continue;
            BigDecimal unitPrice = firstNonNull(item.getActualUnitPrice(), item.getEstUnitPrice(), BigDecimal.ZERO);
            inboundPurchasedItem(req, item, qty, unitPrice);
            totalActual = totalActual.add(qty.multiply(unitPrice));
        }
        req.setStatus("STOCKED");
        req.setStockedAt(LocalDateTime.now());
        req.setStockRemark(body == null ? null : text(body.get("remark")));
        if (totalActual.signum() > 0) req.setTotalActual(totalActual);
        reqMapper.updateById(req);
        logAction(id, "STOCK", StringUtils.hasText(req.getStockRemark()) ? req.getStockRemark() : "已入库", "李后勤", "STAFF");
        return R.ok();
    }

    @SuppressWarnings("unchecked")
    private void applyReceipt(PurchaseRequest req, Long id, Map<String, Object> body) {
        List<PurchaseRequestItem> items = requestItems(id);
        Map<Long, Map<String, Object>> patches = new HashMap<>();
        Object rawItems = body == null ? null : body.get("items");
        if (rawItems instanceof List<?> list) {
            for (Object raw : list) {
                if (!(raw instanceof Map<?, ?> m)) continue;
                Object rawId = m.get("itemId") == null ? m.get("id") : m.get("itemId");
                if (rawId == null) continue;
                patches.put(Long.valueOf(rawId.toString()), (Map<String, Object>) m);
            }
        }

        BigDecimal totalActual = BigDecimal.ZERO;
        boolean anyReceived = false;
        for (PurchaseRequestItem item : items) {
            Map<String, Object> patch = patches.getOrDefault(item.getId(), Map.of());
            BigDecimal defaultReceived = item.getReceivedQty() != null && item.getReceivedQty().signum() > 0
                    ? item.getReceivedQty()
                    : firstNonNull(item.getQty(), BigDecimal.ZERO);
            BigDecimal receivedQty = decimal(patch.get("receivedQty"), defaultReceived);
            if (receivedQty.signum() < 0) throw BizException.of(400, "到货数量不能为负");
            BigDecimal actualPrice = decimal(patch.get("actualUnitPrice"),
                    firstNonNull(item.getActualUnitPrice(), item.getEstUnitPrice(), item.getSourcePrice(), BigDecimal.ZERO));
            if (actualPrice.signum() < 0) throw BizException.of(400, "实付单价不能为负");
            Object rawPartsId = patch.get("partsId");
            if (rawPartsId != null && StringUtils.hasText(rawPartsId.toString())) {
                item.setPartsId(Long.valueOf(rawPartsId.toString()));
            }
            item.setReceivedQty(receivedQty);
            item.setActualUnitPrice(actualPrice);
            itemMapper.updateById(item);
            if (receivedQty.signum() > 0) anyReceived = true;
            totalActual = totalActual.add(receivedQty.multiply(actualPrice));
        }
        if (!anyReceived) throw BizException.of(400, "至少需要一条到货数量大于 0 的明细");
        req.setTotalActual(totalActual);
    }

    private List<PurchaseRequestItem> requestItems(Long id) {
        return itemMapper.selectList(new LambdaQueryWrapper<PurchaseRequestItem>()
                .eq(PurchaseRequestItem::getRequestId, id)
                .orderByAsc(PurchaseRequestItem::getSortNo));
    }

    private void inboundPurchasedItem(PurchaseRequest req, PurchaseRequestItem item, BigDecimal qty, BigDecimal unitPrice) {
        Long partsId = item.getPartsId();
        if (partsId == null) {
            Parts parts = new Parts();
            parts.setSku(generatePurchaseSku(req, item));
            parts.setName(item.getName());
            parts.setSpec(item.getSpec());
            parts.setUnit(StringUtils.hasText(item.getUnit()) ? item.getUnit() : "个");
            parts.setAvgPrice(unitPrice);
            parts.setStatus(1);
            parts.setRemark("采购单 " + req.getRequestNo() + " 自动建档");
            partsMapper.insert(parts);
            partsId = parts.getId();
            item.setPartsId(partsId);
            itemMapper.updateById(item);
        } else if (partsMapper.selectById(partsId) == null) {
            throw BizException.of(404, "配件不存在：" + partsId);
        }

        Inventory inv = inventoryMapper.selectOne(new LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getItemType, "PARTS")
                .eq(Inventory::getItemId, partsId)
                .last("LIMIT 1"));
        if (inv == null) {
            inv = new Inventory();
            inv.setItemType("PARTS");
            inv.setItemId(partsId);
            inv.setWarehouse("MAIN");
            inv.setQty(qty);
            inv.setAvgCost(unitPrice);
            inv.setUpdatedAt(LocalDateTime.now());
            inventoryMapper.insert(inv);
        } else {
            BigDecimal prevQty = firstNonNull(inv.getQty(), BigDecimal.ZERO);
            BigDecimal prevAvg = firstNonNull(inv.getAvgCost(), BigDecimal.ZERO);
            BigDecimal newQty = prevQty.add(qty);
            BigDecimal newAvg = newQty.signum() == 0 ? unitPrice :
                    prevQty.multiply(prevAvg).add(qty.multiply(unitPrice))
                            .divide(newQty, 4, RoundingMode.HALF_UP);
            inv.setQty(newQty);
            inv.setAvgCost(newAvg);
            inv.setUpdatedAt(LocalDateTime.now());
            inventoryMapper.updateById(inv);
        }

        InventoryFlow flow = new InventoryFlow();
        flow.setItemType("PARTS");
        flow.setItemId(partsId);
        flow.setFlowType("IN");
        flow.setQty(qty);
        flow.setUnitPrice(unitPrice);
        flow.setTotalAmount(qty.multiply(unitPrice));
        flow.setWarehouse("MAIN");
        flow.setRefType("PURCHASE");
        flow.setPurchaseRequestId(req.getId());
        UserPrincipal me = AuthContext.current();
        flow.setOperatorId(me == null ? null : me.id());
        flow.setOperatorName(me == null || !StringUtils.hasText(me.realName()) ? "李后勤" : me.realName());
        flow.setRemark(req.getRequestNo() + " · " + item.getName());
        flowMapper.insert(flow);
    }

    private String generatePurchaseSku(PurchaseRequest req, PurchaseRequestItem item) {
        String base = (req.getRequestNo() + "-" + firstNonNull(item.getSortNo(), 0))
                .replaceAll("[^A-Za-z0-9-]", "-");
        return base.length() <= 50 ? base : base.substring(0, 50);
    }

    private void logAction(Long reqId, String action, String comment, String fallbackName, String fallbackRole) {
        UserPrincipal me = AuthContext.current();
        PurchaseApproval a = new PurchaseApproval();
        a.setRequestId(reqId);
        a.setActorId(me == null ? null : me.id());
        a.setActorName(me == null || !StringUtils.hasText(me.realName()) ? fallbackName : me.realName());
        a.setActorRole(primaryRole(me, fallbackRole));
        a.setAction(action); a.setComment(comment);
        approvalMapper.insert(a);
    }

    private Long currentUserId() {
        UserPrincipal me = AuthContext.current();
        return me == null ? null : me.id();
    }

    private String primaryRole(UserPrincipal me, String fallbackRole) {
        if (me == null || me.roles() == null || me.roles().isEmpty()) return fallbackRole;
        if (me.roles().contains(fallbackRole)) return fallbackRole;
        if (me.roles().contains(Roles.BOSS)) return Roles.BOSS;
        if (me.roles().contains(Roles.STAFF)) return Roles.STAFF;
        if (me.roles().contains(Roles.ENGINEER)) return Roles.ENGINEER;
        return me.roles().get(0);
    }

    private void requireRoleIfLoggedIn(String role) {
        UserPrincipal me = AuthContext.current();
        if (me != null && (me.roles() == null || !me.roles().contains(role))) {
            throw BizException.of(403, "无权执行该审批操作");
        }
    }

    private void requireStatusIn(PurchaseRequest req, String... allowed) {
        for (String status : allowed) {
            if (status.equals(req.getStatus())) return;
        }
        throw BizException.of(400, "当前状态不可执行该操作（" + req.getStatus() + "）");
    }

    private String text(Object value) {
        return value == null ? null : value.toString().trim();
    }

    private BigDecimal decimal(Object value, BigDecimal fallback) {
        BigDecimal parsed = decimalOrNull(value);
        return parsed == null ? fallback : parsed;
    }

    private BigDecimal decimalOrNull(Object value) {
        String s = text(value);
        if (!StringUtils.hasText(s)) return null;
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            throw BizException.of(400, "金额或数量格式不正确：" + s);
        }
    }

    private long countStatus(List<PurchaseRequest> rows, String status) {
        return rows.stream().filter(r -> status.equals(r.getStatus())).count();
    }

    private BigDecimal sum(List<PurchaseRequest> rows, java.util.function.Function<PurchaseRequest, BigDecimal> mapper) {
        return rows.stream()
                .map(mapper)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @SafeVarargs
    private final <T> T firstNonNull(T... values) {
        for (T value : values) if (value != null) return value;
        return null;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
