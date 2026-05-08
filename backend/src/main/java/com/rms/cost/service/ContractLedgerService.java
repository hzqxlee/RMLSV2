package com.rms.cost.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.common.BizException;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.cost.entity.TaskCostSummary;
import com.rms.cost.mapper.CostSummaryMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ContractLedgerService {

    private final ContractMapper contractMapper;
    private final ServiceTaskMapper taskMapper;
    private final CostSummaryMapper costMapper;
    private final InstrumentMapper instrumentMapper;
    private final EngineerMapper engineerMapper;

    @Data
    public static class ContractLedgerVO {
        private Long contractId;
        private String contractNo;
        private BigDecimal contractAmount;
        private BigDecimal totalCost;
        private BigDecimal laborCost;
        private BigDecimal partsCostBear;
        private BigDecimal partsCostBillable;
        private BigDecimal expenseCost;
        private BigDecimal revenue;
        private BigDecimal grossProfit;
        private BigDecimal costRatio;
        private Integer taskCount;
        private Integer completedTaskCount;
        private List<InstrumentCostRow> byInstrument;
        private List<EngineerCostRow> byEngineer;
        private List<MonthlyCostRow> monthlyTrend;
    }

    @Data
    public static class InstrumentCostRow {
        private Long instrumentId;
        private String brand;
        private String model;
        private String serialNo;
        private BigDecimal totalCost;
        private BigDecimal laborCost;
        private BigDecimal partsCost;
        private Integer taskCount;
        private Integer repairCount;
    }

    @Data
    public static class EngineerCostRow {
        private Long engineerId;
        private String engineerName;
        private Integer taskCount;
        private BigDecimal totalHours;
        private BigDecimal laborCost;
        private boolean outsourced;
    }

    @Data
    public static class MonthlyCostRow {
        private String month;
        private BigDecimal totalCost;
        private BigDecimal laborCost;
        private BigDecimal partsCost;
        private BigDecimal expenseCost;
    }

    public ContractLedgerVO getLedger(Long contractId) {
        Contract c = contractMapper.selectById(contractId);
        if (c == null) throw BizException.of(404, "合同不存在");

        List<ServiceTask> tasks = taskMapper.selectList(
                new LambdaQueryWrapper<ServiceTask>().eq(ServiceTask::getContractId, contractId));

        List<Long> taskIds = tasks.stream().map(ServiceTask::getId).toList();
        Map<Long, TaskCostSummary> costMap = loadCostMap(taskIds);

        ContractLedgerVO vo = new ContractLedgerVO();
        vo.setContractId(c.getId());
        vo.setContractNo(c.getContractNo());
        vo.setContractAmount(nz(c.getAmount()));
        vo.setTaskCount(tasks.size());
        vo.setCompletedTaskCount((int) tasks.stream()
                .filter(t -> isDone(t.getStatus())).count());

        // Aggregate costs
        BigDecimal labor = BigDecimal.ZERO, partsBear = BigDecimal.ZERO,
                partsBillable = BigDecimal.ZERO, expense = BigDecimal.ZERO,
                total = BigDecimal.ZERO;
        for (TaskCostSummary s : costMap.values()) {
            labor = labor.add(nz(s.getLaborCost()));
            partsBear = partsBear.add(nz(s.getPartsCostBear()));
            partsBillable = partsBillable.add(nz(s.getPartsCostBillable()));
            expense = expense.add(nz(s.getExpenseCost()));
            total = total.add(nz(s.getTotalCost()));
        }
        vo.setLaborCost(labor);
        vo.setPartsCostBear(partsBear);
        vo.setPartsCostBillable(partsBillable);
        vo.setExpenseCost(expense);
        vo.setTotalCost(total);

        // Revenue calculation: contract amount + additional billable parts
        BigDecimal contractAmount = nz(c.getAmount());
        BigDecimal revenue = contractAmount.add(partsBillable);
        vo.setRevenue(revenue);
        vo.setGrossProfit(revenue.subtract(total));
        vo.setCostRatio(contractAmount.compareTo(BigDecimal.ZERO) > 0
                ? total.divide(contractAmount, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100))
                : BigDecimal.ZERO);

        vo.setByInstrument(buildByInstrument(tasks, costMap));
        vo.setByEngineer(buildByEngineer(tasks, costMap));
        vo.setMonthlyTrend(buildMonthlyTrend(c, tasks, costMap));

        return vo;
    }

    private List<InstrumentCostRow> buildByInstrument(List<ServiceTask> tasks, Map<Long, TaskCostSummary> costMap) {
        Map<Long, InstrumentCostRow> map = new LinkedHashMap<>();
        for (ServiceTask t : tasks) {
            if (t.getInstrumentId() == null) continue;
            InstrumentCostRow row = map.computeIfAbsent(t.getInstrumentId(), k -> {
                InstrumentCostRow r = new InstrumentCostRow();
                r.setInstrumentId(k);
                Instrument inst = instrumentMapper.selectById(k);
                if (inst != null) {
                    r.setBrand(inst.getBrand());
                    r.setModel(inst.getModel());
                    r.setSerialNo(inst.getSerialNo());
                }
                r.setTotalCost(BigDecimal.ZERO);
                r.setLaborCost(BigDecimal.ZERO);
                r.setPartsCost(BigDecimal.ZERO);
                r.setTaskCount(0);
                r.setRepairCount(0);
                return r;
            });
            row.setTaskCount(row.getTaskCount() + 1);
            if ("REPAIR".equals(t.getTaskType())) row.setRepairCount(row.getRepairCount() + 1);

            TaskCostSummary s = costMap.get(t.getId());
            if (s != null) {
                row.setTotalCost(row.getTotalCost().add(nz(s.getTotalCost())));
                row.setLaborCost(row.getLaborCost().add(nz(s.getLaborCost())));
                row.setPartsCost(row.getPartsCost().add(nz(s.getPartsCostBear())).add(nz(s.getPartsCostBillable())));
            }
        }
        List<InstrumentCostRow> list = new ArrayList<>(map.values());
        list.sort((a, b) -> b.getTotalCost().compareTo(a.getTotalCost()));
        return list;
    }

    private List<EngineerCostRow> buildByEngineer(List<ServiceTask> tasks, Map<Long, TaskCostSummary> costMap) {
        Map<Long, EngineerCostRow> map = new LinkedHashMap<>();
        for (ServiceTask t : tasks) {
            if (t.getPrimaryEngineerId() == null) continue;
            EngineerCostRow row = map.computeIfAbsent(t.getPrimaryEngineerId(), k -> {
                EngineerCostRow r = new EngineerCostRow();
                r.setEngineerId(k);
                Engineer e = engineerMapper.selectById(k);
                if (e != null) {
                    r.setEngineerName(e.getRealName());
                    r.setOutsourced(Integer.valueOf(1).equals(e.getIsOutsourced()));
                }
                r.setTaskCount(0);
                r.setTotalHours(BigDecimal.ZERO);
                r.setLaborCost(BigDecimal.ZERO);
                return r;
            });
            row.setTaskCount(row.getTaskCount() + 1);

            TaskCostSummary s = costMap.get(t.getId());
            if (s != null) {
                row.setTotalHours(row.getTotalHours().add(nz(s.getTotalHours())));
                row.setLaborCost(row.getLaborCost().add(nz(s.getLaborCost())));
            }
        }
        List<EngineerCostRow> list = new ArrayList<>(map.values());
        list.sort((a, b) -> b.getLaborCost().compareTo(a.getLaborCost()));
        return list;
    }

    private List<MonthlyCostRow> buildMonthlyTrend(Contract contract, List<ServiceTask> tasks, Map<Long, TaskCostSummary> costMap) {
        Map<String, MonthlyCostRow> map = new LinkedHashMap<>();
        for (YearMonth ym : contractTrendMonths(contract, tasks)) {
            map.put(ym.toString(), new MonthlyCostRow());
        }
        for (var entry : map.entrySet()) {
            entry.getValue().setMonth(entry.getKey());
            entry.getValue().setTotalCost(BigDecimal.ZERO);
            entry.getValue().setLaborCost(BigDecimal.ZERO);
            entry.getValue().setPartsCost(BigDecimal.ZERO);
            entry.getValue().setExpenseCost(BigDecimal.ZERO);
        }

        for (ServiceTask t : tasks) {
            if (t.getCreatedAt() == null) continue;
            String ym = YearMonth.from(t.getCreatedAt()).toString();
            MonthlyCostRow row = map.get(ym);
            if (row == null) continue;

            TaskCostSummary s = costMap.get(t.getId());
            if (s != null) {
                row.setTotalCost(row.getTotalCost().add(nz(s.getTotalCost())));
                row.setLaborCost(row.getLaborCost().add(nz(s.getLaborCost())));
                row.setPartsCost(row.getPartsCost().add(nz(s.getPartsCostBear())).add(nz(s.getPartsCostBillable())));
                row.setExpenseCost(row.getExpenseCost().add(nz(s.getExpenseCost())));
            }
        }
        return new ArrayList<>(map.values());
    }

    private List<YearMonth> contractTrendMonths(Contract contract, List<ServiceTask> tasks) {
        YearMonth now = YearMonth.now();
        YearMonth start = contract.getStartDate() == null
                ? tasks.stream()
                    .filter(t -> t.getCreatedAt() != null)
                    .map(t -> YearMonth.from(t.getCreatedAt()))
                    .min(Comparator.naturalOrder())
                    .orElse(now)
                : YearMonth.from(contract.getStartDate());

        YearMonth end = now;
        if (contract.getEndDate() != null) {
            YearMonth contractEnd = YearMonth.from(contract.getEndDate());
            if (contractEnd.isBefore(end)) end = contractEnd;
        }
        if (end.isBefore(start)) end = start;

        List<YearMonth> months = new ArrayList<>();
        for (YearMonth ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
            months.add(ym);
        }
        return months;
    }

    private Map<Long, TaskCostSummary> loadCostMap(List<Long> taskIds) {
        if (taskIds.isEmpty()) return Map.of();
        List<TaskCostSummary> list = costMapper.selectBatchIds(taskIds);
        return list.stream().collect(Collectors.toMap(TaskCostSummary::getTaskId, s -> s));
    }

    private boolean isDone(String status) {
        return "DONE".equals(status) || "VERIFIED".equals(status) || "CLOSED".equals(status);
    }

    private BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
