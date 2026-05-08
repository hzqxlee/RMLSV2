package com.rms.cost.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.common.BizException;
import com.rms.cost.entity.TaskCostSummary;
import com.rms.cost.entity.TaskExpense;
import com.rms.cost.entity.TaskPartsUsage;
import com.rms.cost.entity.TaskTimesheet;
import com.rms.cost.mapper.CostSummaryMapper;
import com.rms.cost.mapper.ExpenseMapper;
import com.rms.cost.mapper.PartsUsageMapper;
import com.rms.cost.mapper.TimesheetMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.inventory.entity.Inventory;
import com.rms.inventory.entity.InventoryFlow;
import com.rms.inventory.entity.Parts;
import com.rms.inventory.mapper.InventoryFlowMapper;
import com.rms.inventory.mapper.InventoryMapper;
import com.rms.inventory.mapper.PartsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TaskCostService {

    private final TimesheetMapper timesheetMapper;
    private final ExpenseMapper expenseMapper;
    private final PartsUsageMapper partsUsageMapper;
    private final CostSummaryMapper summaryMapper;
    private final EngineerMapper engineerMapper;
    private final PartsMapper partsMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryFlowMapper inventoryFlowMapper;

    @Transactional
    public Long addPartsUsage(Long taskId, Long partsId, BigDecimal qty, String costOwner,
                              String remark, String operatorName) {
        if (qty == null || qty.signum() <= 0) throw BizException.of(400, "Quantity must be positive");

        Parts parts = partsMapper.selectById(partsId);
        if (parts == null) throw BizException.of(404, "Parts not found");

        Inventory inv = inventoryMapper.selectOne(new LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getItemType, "PARTS")
                .eq(Inventory::getItemId, partsId)
                .last("LIMIT 1"));
        if (inv == null) throw BizException.of(400, "No stock record for this part");
        if (inv.getQty().compareTo(qty) < 0) throw BizException.of(400, "Insufficient stock: " + inv.getQty());

        BigDecimal unitCost = inv.getAvgCost() == null ? BigDecimal.ZERO : inv.getAvgCost();
        BigDecimal totalCost = unitCost.multiply(qty);

        TaskPartsUsage usage = new TaskPartsUsage();
        usage.setTaskId(taskId);
        usage.setPartsId(partsId);
        usage.setPartsName(parts.getName());
        usage.setQty(qty);
        usage.setUnitCost(unitCost);
        usage.setTotalCost(totalCost);
        usage.setCostOwner(costOwner == null ? "CONTRACT" : costOwner);
        usage.setRemark(remark);
        usage.setUsedAt(LocalDateTime.now());
        partsUsageMapper.insert(usage);

        InventoryFlow flow = new InventoryFlow();
        flow.setItemType("PARTS");
        flow.setItemId(partsId);
        flow.setFlowType("OUT");
        flow.setQty(qty);
        flow.setUnitPrice(unitCost);
        flow.setTotalAmount(totalCost);
        flow.setRefType("TASK");
        flow.setTaskId(taskId);
        flow.setCostOwner(usage.getCostOwner());
        flow.setOperatorName(operatorName == null || operatorName.isBlank() ? "System" : operatorName);
        flow.setRemark(remark);
        inventoryFlowMapper.insert(flow);

        inv.setQty(inv.getQty().subtract(qty));
        inv.setUpdatedAt(LocalDateTime.now());
        inventoryMapper.updateById(inv);

        recompute(taskId);
        return usage.getId();
    }

    @Transactional
    public TaskCostSummary recompute(Long taskId) {
        List<TaskTimesheet> tss = timesheetMapper.selectList(new LambdaQueryWrapper<TaskTimesheet>()
                .eq(TaskTimesheet::getTaskId, taskId)
                .orderByAsc(TaskTimesheet::getEventTime));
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

        List<TaskPartsUsage> pus = partsUsageMapper.selectList(new LambdaQueryWrapper<TaskPartsUsage>()
                .eq(TaskPartsUsage::getTaskId, taskId));
        BigDecimal partsBear = pus.stream()
                .filter(p -> "CONTRACT".equals(p.getCostOwner()))
                .map(p -> p.getTotalCost() == null ? BigDecimal.ZERO : p.getTotalCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal partsBillable = pus.stream()
                .filter(p -> "CUSTOMER".equals(p.getCostOwner()))
                .map(p -> p.getTotalCost() == null ? BigDecimal.ZERO : p.getTotalCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<TaskExpense> exps = expenseMapper.selectList(new LambdaQueryWrapper<TaskExpense>()
                .eq(TaskExpense::getTaskId, taskId)
                .eq(TaskExpense::getApprovalStatus, "APPROVED"));
        BigDecimal expense = exps.stream()
                .map(e -> e.getAmount() == null ? BigDecimal.ZERO : e.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCost = laborCost.add(partsBear).add(expense);
        BigDecimal revenue = partsBillable;
        BigDecimal profit = revenue.subtract(totalCost);

        TaskCostSummary summary = summaryMapper.selectById(taskId);
        boolean isNew = summary == null;
        if (isNew) {
            summary = new TaskCostSummary();
            summary.setTaskId(taskId);
        }
        summary.setLaborCost(laborCost);
        summary.setPartsCostBear(partsBear);
        summary.setPartsCostBillable(partsBillable);
        summary.setExpenseCost(expense);
        summary.setTotalCost(totalCost);
        summary.setRevenue(revenue);
        summary.setGrossProfit(profit);
        summary.setTotalHours(totalHours);
        summary.setEngineerCount(hoursByEng.size());
        summary.setUpdatedAt(LocalDateTime.now());
        if (isNew) summaryMapper.insert(summary); else summaryMapper.updateById(summary);
        return summary;
    }

    private Map<Long, List<TaskTimesheet>> groupBy(List<TaskTimesheet> list) {
        Map<Long, List<TaskTimesheet>> out = new HashMap<>();
        for (TaskTimesheet item : list) out.computeIfAbsent(item.getEngineerId(), k -> new ArrayList<>()).add(item);
        return out;
    }
}
