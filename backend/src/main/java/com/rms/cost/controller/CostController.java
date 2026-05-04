package com.rms.cost.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.cost.entity.*;
import com.rms.cost.mapper.CostSummaryMapper;
import com.rms.cost.mapper.ExpenseMapper;
import com.rms.cost.mapper.PartsUsageMapper;
import com.rms.cost.mapper.TimesheetMapper;
import com.rms.common.BizException;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.inventory.entity.Inventory;
import com.rms.inventory.entity.InventoryFlow;
import com.rms.inventory.entity.Parts;
import com.rms.inventory.mapper.InventoryFlowMapper;
import com.rms.inventory.mapper.InventoryMapper;
import com.rms.inventory.mapper.PartsMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/cost")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class CostController {

    private final TimesheetMapper timesheetMapper;
    private final ExpenseMapper expenseMapper;
    private final PartsUsageMapper partsUsageMapper;
    private final CostSummaryMapper summaryMapper;
    private final EngineerMapper engineerMapper;
    private final PartsMapper partsMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryFlowMapper inventoryFlowMapper;

    @Data public static class TaskCostView {
        private TaskCostSummary summary;
        private List<TaskTimesheet> timesheet;
        private List<TaskExpense> expenses;
        private List<TaskPartsUsage> partsUsage;
    }

    @GetMapping("/task/{taskId}")
    public R<TaskCostView> taskCost(@PathVariable Long taskId) {
        TaskCostView v = new TaskCostView();
        v.setSummary(summaryMapper.selectById(taskId));
        v.setTimesheet(timesheetMapper.selectList(new LambdaQueryWrapper<TaskTimesheet>().eq(TaskTimesheet::getTaskId, taskId).orderByAsc(TaskTimesheet::getEventTime)));
        v.setExpenses(expenseMapper.selectList(new LambdaQueryWrapper<TaskExpense>().eq(TaskExpense::getTaskId, taskId)));
        v.setPartsUsage(partsUsageMapper.selectList(new LambdaQueryWrapper<TaskPartsUsage>().eq(TaskPartsUsage::getTaskId, taskId)));
        return R.ok(v);
    }

    @Transactional
    @PostMapping("/task/{taskId}/timesheet")
    public R<Long> addTimesheet(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        TaskTimesheet t = new TaskTimesheet();
        t.setTaskId(taskId);
        t.setEngineerId(Long.valueOf(body.getOrDefault("engineerId", 1).toString()));
        t.setEventType((String) body.get("eventType"));
        t.setEventTime(LocalDateTime.now());
        t.setSource((String) body.getOrDefault("source", "MANUAL"));
        t.setNote((String) body.get("note"));
        timesheetMapper.insert(t);
        recompute(taskId);
        return R.ok(t.getId());
    }

    /** 所有待审批差旅/费用，老板用。 */
    @GetMapping("/expense/pending")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<List<TaskExpense>> pendingExpenses() {
        return R.ok(expenseMapper.selectList(
                new LambdaQueryWrapper<TaskExpense>()
                        .eq(TaskExpense::getApprovalStatus, "PENDING")
                        .orderByDesc(TaskExpense::getId)));
    }

    @PostMapping("/expense/{id}/approve")
    @RequireRole({Roles.BOSS})
    public R<Void> approveExpense(@PathVariable Long id) {
        TaskExpense e = expenseMapper.selectById(id);
        if (e == null) throw BizException.of(404, "费用记录不存在");
        // Atomic check-and-set to prevent two approvers from racing on the same row.
        TaskExpense patch = new TaskExpense();
        patch.setApprovalStatus("APPROVED");
        int changed = expenseMapper.update(patch, new LambdaQueryWrapper<TaskExpense>()
                .eq(TaskExpense::getId, id)
                .eq(TaskExpense::getApprovalStatus, "PENDING"));
        if (changed == 0) throw BizException.of(400, "当前状态不可审批（可能已被其他人处理）");
        return R.ok();
    }

    @PostMapping("/expense/{id}/reject")
    @RequireRole({Roles.BOSS})
    public R<Void> rejectExpense(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        TaskExpense e = expenseMapper.selectById(id);
        if (e == null) throw BizException.of(404, "费用记录不存在");
        TaskExpense patch = new TaskExpense();
        patch.setApprovalStatus("REJECTED");
        if (body != null && body.get("reason") != null) {
            patch.setRemark((e.getRemark() == null ? "" : e.getRemark() + " | ") + "[驳回] " + body.get("reason"));
        }
        int changed = expenseMapper.update(patch, new LambdaQueryWrapper<TaskExpense>()
                .eq(TaskExpense::getId, id)
                .eq(TaskExpense::getApprovalStatus, "PENDING"));
        if (changed == 0) throw BizException.of(400, "当前状态不可驳回（可能已被其他人处理）");
        return R.ok();
    }

    @Transactional
    @PostMapping("/task/{taskId}/expense")
    public R<Long> addExpense(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        TaskExpense e = new TaskExpense();
        e.setTaskId(taskId);
        e.setEngineerId(Long.valueOf(body.getOrDefault("engineerId", 1).toString()));
        e.setEngineerName((String) body.getOrDefault("engineerName", "工程师"));
        e.setExpenseType((String) body.getOrDefault("expenseType", "OTHER"));
        e.setAmount(new BigDecimal(body.getOrDefault("amount", "0").toString()));
        e.setOccurredOn(java.time.LocalDate.now());
        e.setApprovalStatus(e.getAmount().compareTo(BigDecimal.valueOf(50)) <= 0 ? "APPROVED" : "PENDING");
        e.setRemark((String) body.get("remark"));
        expenseMapper.insert(e);
        recompute(taskId);
        return R.ok(e.getId());
    }

    /**
     * 任务领用配件：从库存扣减 + 写 inventory_flow(OUT) + 写 task_parts_usage + 重算成本。
     * 一步到位，避免前端还要调多个接口。
     */
    @Transactional
    @PostMapping("/task/{taskId}/parts-usage")
    public R<Long> addPartsUsage(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        Long partsId = Long.valueOf(body.get("partsId").toString());
        BigDecimal qty = new BigDecimal(body.get("qty").toString());
        if (qty.signum() <= 0) throw BizException.of(400, "数量必须大于 0");
        String costOwner = (String) body.getOrDefault("costOwner", "CONTRACT");
        String remark = (String) body.get("remark");

        Parts parts = partsMapper.selectById(partsId);
        if (parts == null) throw BizException.of(404, "配件不存在");

        Inventory inv = inventoryMapper.selectOne(new LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getItemType, "PARTS").eq(Inventory::getItemId, partsId).last("LIMIT 1"));
        if (inv == null) throw BizException.of(400, "该配件无库存记录");
        if (inv.getQty().compareTo(qty) < 0) throw BizException.of(400, "库存不足，仅剩 " + inv.getQty());

        BigDecimal unitCost = inv.getAvgCost() == null ? BigDecimal.ZERO : inv.getAvgCost();
        BigDecimal totalCost = unitCost.multiply(qty);

        // 1. 写 task_parts_usage
        TaskPartsUsage u = new TaskPartsUsage();
        u.setTaskId(taskId); u.setPartsId(partsId); u.setPartsName(parts.getName());
        u.setQty(qty); u.setUnitCost(unitCost); u.setTotalCost(totalCost);
        u.setCostOwner(costOwner); u.setRemark(remark);
        u.setUsedAt(LocalDateTime.now());
        partsUsageMapper.insert(u);

        // 2. 写 inventory_flow(OUT)
        InventoryFlow flow = new InventoryFlow();
        flow.setItemType("PARTS"); flow.setItemId(partsId);
        flow.setFlowType("OUT"); flow.setQty(qty);
        flow.setUnitPrice(unitCost); flow.setTotalAmount(totalCost);
        flow.setRefType("TASK"); flow.setTaskId(taskId);
        flow.setCostOwner(costOwner);
        var me = com.rms.auth.AuthContext.current();
        flow.setOperatorName(me != null ? me.realName() : "系统");
        flow.setRemark(remark);
        inventoryFlowMapper.insert(flow);

        // 3. 扣减库存
        inv.setQty(inv.getQty().subtract(qty));
        inv.setUpdatedAt(LocalDateTime.now());
        inventoryMapper.updateById(inv);

        // 4. 重算成本
        recompute(taskId);
        return R.ok(u.getId());
    }

    @Transactional
    @PostMapping("/task/{taskId}/recompute")
    public R<TaskCostSummary> manualRecompute(@PathVariable Long taskId) {
        return R.ok(recompute(taskId));
    }

    // NOTE: intentionally private — all callers (addTimesheet / addExpense / addPartsUsage /
    // manualRecompute) are already @Transactional, so recompute() runs inside the caller's tx.
    // Adding @Transactional here would not take effect due to self-invocation bypassing the proxy.
    private TaskCostSummary recompute(Long taskId) {
        List<TaskTimesheet> tss = timesheetMapper.selectList(new LambdaQueryWrapper<TaskTimesheet>().eq(TaskTimesheet::getTaskId, taskId).orderByAsc(TaskTimesheet::getEventTime));
        Map<Long, BigDecimal> hoursByEng = new HashMap<>();
        for (Map.Entry<Long, List<TaskTimesheet>> e : groupBy(tss).entrySet()) {
            List<TaskTimesheet> list = e.getValue();
            LocalDateTime start = null;
            BigDecimal total = BigDecimal.ZERO;
            for (TaskTimesheet t : list) {
                if ("START_WORK".equals(t.getEventType()) || "RESUME".equals(t.getEventType())) {
                    start = t.getEventTime();
                } else if (("LEAVE".equals(t.getEventType()) || "PAUSE".equals(t.getEventType())) && start != null) {
                    long minutes = Duration.between(start, t.getEventTime()).toMinutes();
                    total = total.add(new BigDecimal(minutes).divide(new BigDecimal(60), 2, RoundingMode.HALF_UP));
                    start = null;
                }
            }
            if (start != null) {
                long minutes = Duration.between(start, LocalDateTime.now()).toMinutes();
                total = total.add(new BigDecimal(minutes).divide(new BigDecimal(60), 2, RoundingMode.HALF_UP));
            }
            hoursByEng.put(e.getKey(), total);
        }

        BigDecimal totalHours = hoursByEng.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal laborCost = BigDecimal.ZERO;
        // 一次查所有相关工程师,避免 N+1(原实现每个工程师都单独 selectById)。
        if (!hoursByEng.isEmpty()) {
            Map<Long, Engineer> engById = new HashMap<>();
            for (Engineer eng : engineerMapper.selectBatchIds(hoursByEng.keySet())) {
                engById.put(eng.getId(), eng);
            }
            for (Map.Entry<Long, BigDecimal> e : hoursByEng.entrySet()) {
                Engineer eng = engById.get(e.getKey());
                if (eng != null && eng.getHourlyRate() != null) {
                    laborCost = laborCost.add(e.getValue().multiply(eng.getHourlyRate()));
                }
            }
        }

        List<TaskPartsUsage> pus = partsUsageMapper.selectList(new LambdaQueryWrapper<TaskPartsUsage>().eq(TaskPartsUsage::getTaskId, taskId));
        BigDecimal partsBear = pus.stream().filter(p -> "CONTRACT".equals(p.getCostOwner())).map(p -> p.getTotalCost() == null ? BigDecimal.ZERO : p.getTotalCost()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal partsBillable = pus.stream().filter(p -> "CUSTOMER".equals(p.getCostOwner())).map(p -> p.getTotalCost() == null ? BigDecimal.ZERO : p.getTotalCost()).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<TaskExpense> exps = expenseMapper.selectList(new LambdaQueryWrapper<TaskExpense>().eq(TaskExpense::getTaskId, taskId).eq(TaskExpense::getApprovalStatus, "APPROVED"));
        BigDecimal expense = exps.stream().map(TaskExpense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCost = laborCost.add(partsBear).add(expense);
        BigDecimal revenue = partsBillable;
        BigDecimal profit = revenue.subtract(totalCost);

        TaskCostSummary s = summaryMapper.selectById(taskId);
        boolean isNew = (s == null);
        if (isNew) { s = new TaskCostSummary(); s.setTaskId(taskId); }
        s.setLaborCost(laborCost);
        s.setPartsCostBear(partsBear);
        s.setPartsCostBillable(partsBillable);
        s.setExpenseCost(expense);
        s.setTotalCost(totalCost);
        s.setRevenue(revenue);
        s.setGrossProfit(profit);
        s.setTotalHours(totalHours);
        s.setEngineerCount(hoursByEng.size());
        s.setUpdatedAt(LocalDateTime.now());
        if (isNew) summaryMapper.insert(s); else summaryMapper.updateById(s);
        return s;
    }

    private Map<Long, List<TaskTimesheet>> groupBy(List<TaskTimesheet> list) {
        Map<Long, List<TaskTimesheet>> m = new HashMap<>();
        for (TaskTimesheet t : list) m.computeIfAbsent(t.getEngineerId(), k -> new ArrayList<>()).add(t);
        return m;
    }
}
