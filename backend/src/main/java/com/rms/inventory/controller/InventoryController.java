package com.rms.inventory.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.cost.service.TaskCostService;
import com.rms.inventory.entity.Inventory;
import com.rms.inventory.entity.InventoryFlow;
import com.rms.inventory.entity.Parts;
import com.rms.inventory.mapper.InventoryFlowMapper;
import com.rms.inventory.mapper.InventoryMapper;
import com.rms.inventory.mapper.PartsMapper;
import com.rms.task.service.TaskAccessService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/inventory")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class InventoryController {

    private final PartsMapper partsMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryFlowMapper flowMapper;
    private final JdbcTemplate jdbc;
    private final TaskCostService taskCostService;
    private final TaskAccessService taskAccessService;

    @Data public static class PartsWithStock {
        private Parts parts;
        private BigDecimal qty;
        private BigDecimal avgCost;
        private boolean belowSafety;
    }

    @GetMapping("/parts")
    public R<PageResult<PartsWithStock>> listParts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean belowSafety,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LambdaQueryWrapper<Parts> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) qw.and(w -> w.like(Parts::getName, keyword).or().like(Parts::getSku, keyword));
        if (StringUtils.hasText(category)) qw.eq(Parts::getCategory, category);
        qw.orderByAsc(Parts::getId);
        Page<Parts> p = partsMapper.selectPage(new Page<>(page, size), qw);

        List<PartsWithStock> items = p.getRecords().stream().map(parts -> {
            PartsWithStock pws = new PartsWithStock();
            pws.setParts(parts);
            LambdaQueryWrapper<Inventory> iq = new LambdaQueryWrapper<>();
            iq.eq(Inventory::getItemType, "PARTS").eq(Inventory::getItemId, parts.getId()).last("LIMIT 1");
            Inventory inv = inventoryMapper.selectOne(iq);
            pws.setQty(inv != null ? inv.getQty() : BigDecimal.ZERO);
            pws.setAvgCost(inv != null ? inv.getAvgCost() : BigDecimal.ZERO);
            pws.setBelowSafety(parts.getSafetyStock() != null && pws.getQty().intValue() < parts.getSafetyStock());
            return pws;
        }).toList();

        if (Boolean.TRUE.equals(belowSafety)) {
            items = items.stream().filter(PartsWithStock::isBelowSafety).toList();
        }

        // 工程师不可见均价和成本
        if (AuthContext.isEngineerOnly()) {
            items.forEach(i -> { i.setAvgCost(null); });
        }

        return R.ok(PageResult.of(p.getTotal(), items));
    }

    @Transactional
    @PostMapping("/parts")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> createPart(@RequestBody Parts part) {
        if (!StringUtils.hasText(part.getName())) throw BizException.of(400, "配件名称不能为空");
        if (part.getStatus() == null) part.setStatus(1);
        partsMapper.insert(part);
        return R.ok(part.getId());
    }

    @PutMapping("/parts/{id}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> updatePart(@PathVariable Long id, @RequestBody Parts patch) {
        Parts old = partsMapper.selectById(id);
        if (old == null) throw BizException.of(404, "配件不存在");
        if (StringUtils.hasText(patch.getName())) old.setName(patch.getName());
        if (patch.getSku() != null) old.setSku(patch.getSku());
        if (patch.getBrand() != null) old.setBrand(patch.getBrand());
        if (patch.getCategory() != null) old.setCategory(patch.getCategory());
        if (patch.getSpec() != null) old.setSpec(patch.getSpec());
        if (patch.getUnit() != null) old.setUnit(patch.getUnit());
        if (patch.getSafetyStock() != null) old.setSafetyStock(patch.getSafetyStock());
        if (patch.getRemark() != null) old.setRemark(patch.getRemark());
        partsMapper.updateById(old);
        return R.ok();
    }

    @DeleteMapping("/parts/{id}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> deletePart(@PathVariable Long id) {
        if (partsMapper.selectById(id) == null) throw BizException.of(404, "配件不存在");
        Long flowCount = flowMapper.selectCount(
                new LambdaQueryWrapper<InventoryFlow>().eq(InventoryFlow::getItemId, id));
        if (flowCount != null && flowCount > 0) throw BizException.of(400, "该配件有出入库流水，不能删除");
        partsMapper.deleteById(id);
        return R.ok();
    }

    @GetMapping("/flows")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<PageResult<InventoryFlow>> listFlows(
            @RequestParam(required = false) String flowType,
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) Long taskId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "30") int size) {
        LambdaQueryWrapper<InventoryFlow> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(flowType)) qw.eq(InventoryFlow::getFlowType, flowType);
        if (itemId != null) qw.eq(InventoryFlow::getItemId, itemId);
        if (taskId != null) qw.eq(InventoryFlow::getTaskId, taskId);
        qw.orderByDesc(InventoryFlow::getId);
        Page<InventoryFlow> p = flowMapper.selectPage(new Page<>(page, size), qw);
        return R.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @Transactional
    @PostMapping("/in")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> inbound(@RequestBody Map<String, Object> body) {
        Long partsId = Long.valueOf(body.get("partsId").toString());
        BigDecimal qty = new BigDecimal(body.get("qty").toString());
        if (qty.signum() <= 0) throw BizException.of(400, "入库数量必须大于 0");
        BigDecimal unitPrice = body.get("unitPrice") == null
                ? BigDecimal.ZERO
                : new BigDecimal(body.get("unitPrice").toString());
        if (unitPrice.signum() < 0) throw BizException.of(400, "入库单价不能为负");
        String refType = (String) body.getOrDefault("refType", "MANUAL");
        Long refId = body.get("purchaseRequestId") == null ? null : Long.valueOf(body.get("purchaseRequestId").toString());
        String remark = (String) body.get("remark");

        Parts parts = partsMapper.selectById(partsId);
        if (parts == null) throw BizException.of(404, "配件不存在");

        LambdaQueryWrapper<Inventory> iq = new LambdaQueryWrapper<>();
        iq.eq(Inventory::getItemType, "PARTS").eq(Inventory::getItemId, partsId).last("LIMIT 1");
        Inventory inv = inventoryMapper.selectOne(iq);

        BigDecimal newQty, newAvgCost;
        if (inv == null) {
            inv = new Inventory();
            inv.setItemType("PARTS"); inv.setItemId(partsId);
            inv.setWarehouse("MAIN");
            newQty = qty;
            newAvgCost = unitPrice;
            inv.setQty(newQty); inv.setAvgCost(newAvgCost);
            inv.setUpdatedAt(LocalDateTime.now());
            inventoryMapper.insert(inv);
        } else {
            BigDecimal prevQty = inv.getQty() == null ? BigDecimal.ZERO : inv.getQty();
            BigDecimal prevAvg = inv.getAvgCost() == null ? BigDecimal.ZERO : inv.getAvgCost();
            newQty = prevQty.add(qty);
            newAvgCost = newQty.signum() == 0
                    ? unitPrice
                    : prevQty.multiply(prevAvg).add(qty.multiply(unitPrice))
                        .divide(newQty, 4, java.math.RoundingMode.HALF_UP);
            inv.setQty(newQty); inv.setAvgCost(newAvgCost);
            inv.setUpdatedAt(LocalDateTime.now());
            inventoryMapper.updateById(inv);
        }

        InventoryFlow flow = new InventoryFlow();
        flow.setItemType("PARTS"); flow.setItemId(partsId);
        flow.setFlowType("IN"); flow.setQty(qty);
        flow.setUnitPrice(unitPrice);
        flow.setTotalAmount(unitPrice.multiply(qty));
        flow.setRefType(refType); flow.setPurchaseRequestId(refId);
        flow.setOperatorName((String) body.getOrDefault("operatorName", "系统"));
        flow.setRemark(remark);
        flowMapper.insert(flow);

        return R.ok(flow.getId());
    }

    @Transactional
    @PostMapping("/out")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> outbound(@RequestBody Map<String, Object> body) {
        Long partsId = Long.valueOf(body.get("partsId").toString());
        BigDecimal qty = new BigDecimal(body.get("qty").toString());
        Long taskId = body.get("taskId") == null ? null : Long.valueOf(body.get("taskId").toString());
        if (taskId == null) throw BizException.of(400, "taskId is required for outbound parts usage");
        String owner = (String) body.getOrDefault("costOwner", "CONTRACT");
        String remark = (String) body.get("remark");
        taskAccessService.requireCanAccess(taskId);
        var me = AuthContext.current();
        String operatorName = me != null ? me.realName() : null;
        return R.ok(taskCostService.addPartsUsage(taskId, partsId, qty, owner, remark, operatorName));
    }

    @GetMapping("/stats")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Map<String, Object>> stats() {
        Long partsCount = partsMapper.selectCount(null);
        // 直接让 DB 做 SUM(qty * COALESCE(avg_cost, 0)),避免把全量 inventory 拉到内存。
        BigDecimal totalValue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(qty * COALESCE(avg_cost, 0)), 0) FROM inventory",
                BigDecimal.class);
        Map<String, Object> m = new HashMap<>();
        m.put("partsSku", partsCount);
        m.put("totalValue", totalValue == null ? BigDecimal.ZERO : totalValue);
        return R.ok(m);
    }
}
