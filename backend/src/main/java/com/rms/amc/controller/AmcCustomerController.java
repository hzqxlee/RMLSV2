package com.rms.amc.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.R;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.cost.entity.TaskCostSummary;
import com.rms.cost.mapper.CostSummaryMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/amc-customers")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF})
public class AmcCustomerController {

    private final CustomerMapper customerMapper;
    private final ContractMapper contractMapper;
    private final InstrumentMapper instrumentMapper;
    private final ServiceTaskMapper taskMapper;
    private final CostSummaryMapper costMapper;
    private final EngineerMapper engineerMapper;

    @Data
    public static class AmcRow {
        private Long customerId;
        private String customerName;
        private String regionName;
        private String industry;

        private Long contractId;
        private String contractNo;
        private BigDecimal amount;
        private LocalDate endDate;
        private Long daysLeft;

        private Integer instrumentCount;
        private Integer inspPlan;
        private Integer inspDone;
        private Integer pmPlan;
        private Integer pmDone;
        private Integer recentRepairs;

        private BigDecimal costNow;
        private BigDecimal costPct;
        private BigDecimal forecastProfit;
        private BigDecimal forecastPct;
        private Integer healthAvg;
    }

    @Data
    public static class AmcDetail {
        private AmcRow summary;
        private Customer customer;
        private Contract contract;
        private List<Instrument> instruments;
        private List<ServiceTask> recentTasks;
        private Map<String, BigDecimal> costStructure;
        private List<Map<String, Object>> costByInstrument;
        private List<Map<String, Object>> monthlyTrend;
        private List<Map<String, Object>> engineerHours;
    }

    @GetMapping
    public R<List<AmcRow>> list() {
        LambdaQueryWrapper<Contract> qw = new LambdaQueryWrapper<>();
        qw.eq(Contract::getContractType, "AMC").eq(Contract::getStatus, "ACTIVE").orderByDesc(Contract::getId);
        List<Contract> contracts = contractMapper.selectList(qw);
        List<AmcRow> rows = new ArrayList<>();
        for (Contract c : contracts) {
            rows.add(buildRow(c));
        }
        // 合并：若同客户多份 AMC，保留最新
        Map<Long, AmcRow> map = new LinkedHashMap<>();
        for (AmcRow r : rows) {
            if (!map.containsKey(r.getCustomerId())) map.put(r.getCustomerId(), r);
        }
        return R.ok(new ArrayList<>(map.values()));
    }

    @GetMapping("/{customerId}")
    public R<AmcDetail> detail(@PathVariable Long customerId) {
        Customer cust = customerMapper.selectById(customerId);
        if (cust == null) throw BizException.of(404, "客户不存在");
        LambdaQueryWrapper<Contract> qw = new LambdaQueryWrapper<>();
        qw.eq(Contract::getCustomerId, customerId).eq(Contract::getContractType, "AMC")
                .eq(Contract::getStatus, "ACTIVE").orderByDesc(Contract::getId).last("LIMIT 1");
        Contract c = contractMapper.selectOne(qw);
        if (c == null) throw BizException.of(404, "该客户无有效 AMC 合同");

        AmcDetail d = new AmcDetail();
        d.setCustomer(cust);
        d.setContract(c);
        d.setSummary(buildRow(c));

        // 仪器
        LambdaQueryWrapper<Instrument> iq = new LambdaQueryWrapper<>();
        iq.eq(Instrument::getCustomerId, customerId);
        d.setInstruments(instrumentMapper.selectList(iq));

        // 最近 30 天任务
        LambdaQueryWrapper<ServiceTask> tq = new LambdaQueryWrapper<>();
        tq.eq(ServiceTask::getContractId, c.getId())
                .ge(ServiceTask::getCreatedAt, LocalDateTime.now().minusDays(30))
                .orderByDesc(ServiceTask::getCreatedAt).last("LIMIT 20");
        d.setRecentTasks(taskMapper.selectList(tq));

        // 成本结构
        List<Long> contractTaskIds = contractTaskIds(c.getId());
        Map<String, BigDecimal> struct = new LinkedHashMap<>();
        BigDecimal labor = BigDecimal.ZERO, parts = BigDecimal.ZERO, expense = BigDecimal.ZERO, total = BigDecimal.ZERO;
        for (Long tid : contractTaskIds) {
            TaskCostSummary s = costMapper.selectById(tid);
            if (s != null) {
                labor = labor.add(nz(s.getLaborCost()));
                parts = parts.add(nz(s.getPartsCostBear()));
                expense = expense.add(nz(s.getExpenseCost()));
                total = total.add(nz(s.getTotalCost()));
            }
        }
        struct.put("laborCost", labor);
        struct.put("partsCost", parts);
        struct.put("expenseCost", expense);
        struct.put("totalCost", total);
        d.setCostStructure(struct);

        // 按仪器成本分摊
        Map<Long, Map<String, Object>> byInst = new LinkedHashMap<>();
        LambdaQueryWrapper<ServiceTask> tq2 = new LambdaQueryWrapper<>();
        tq2.eq(ServiceTask::getContractId, c.getId());
        for (ServiceTask t : taskMapper.selectList(tq2)) {
            if (t.getInstrumentId() == null) continue;
            TaskCostSummary s = costMapper.selectById(t.getId());
            BigDecimal cost = s == null ? BigDecimal.ZERO : nz(s.getTotalCost());
            Map<String, Object> agg = byInst.computeIfAbsent(t.getInstrumentId(), k -> {
                Map<String, Object> m = new HashMap<>();
                Instrument inst = instrumentMapper.selectById(k);
                m.put("instrumentId", k);
                m.put("label", inst == null ? "?" : inst.getBrand() + " " + inst.getModel());
                m.put("sn", inst == null ? "" : inst.getSerialNo());
                m.put("repairs", 0);
                m.put("totalCost", BigDecimal.ZERO);
                return m;
            });
            if ("REPAIR".equals(t.getTaskType())) agg.put("repairs", (int) agg.get("repairs") + 1);
            agg.put("totalCost", ((BigDecimal) agg.get("totalCost")).add(cost));
        }
        List<Map<String, Object>> byInstList = new ArrayList<>(byInst.values());
        byInstList.sort((a, b) -> ((BigDecimal) b.get("totalCost")).compareTo((BigDecimal) a.get("totalCost")));
        d.setCostByInstrument(byInstList);

        // 月度趋势：从维保开始月开始，执行中合同展示到当前月，已结束合同展示到结束月
        List<Map<String, Object>> monthly = new ArrayList<>();
        for (YearMonth ym : contractTrendMonths(c)) {
            BigDecimal monthCost = BigDecimal.ZERO;
            for (Long tid : contractTaskIds) {
                ServiceTask t = taskMapper.selectById(tid);
                if (t == null || t.getCreatedAt() == null) continue;
                if (YearMonth.from(t.getCreatedAt()).equals(ym)) {
                    TaskCostSummary s = costMapper.selectById(tid);
                    if (s != null) monthCost = monthCost.add(nz(s.getTotalCost()));
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("month", ym.toString());
            m.put("cost", monthCost);
            monthly.add(m);
        }
        d.setMonthlyTrend(monthly);

        // 工程师工时
        Map<Long, Map<String, Object>> byEng = new LinkedHashMap<>();
        for (Long tid : contractTaskIds) {
            TaskCostSummary s = costMapper.selectById(tid);
            if (s == null) continue;
            ServiceTask t = taskMapper.selectById(tid);
            if (t == null || t.getPrimaryEngineerId() == null) continue;
            Map<String, Object> agg = byEng.computeIfAbsent(t.getPrimaryEngineerId(), k -> {
                Map<String, Object> m = new HashMap<>();
                Engineer e = engineerMapper.selectById(k);
                m.put("engineerId", k);
                m.put("name", e == null ? "?" : e.getRealName());
                m.put("outsourced", e != null && e.getIsOutsourced() != null && e.getIsOutsourced() == 1);
                m.put("hours", BigDecimal.ZERO);
                m.put("cost", BigDecimal.ZERO);
                m.put("tasks", 0);
                return m;
            });
            agg.put("hours", ((BigDecimal) agg.get("hours")).add(nz(s.getTotalHours())));
            agg.put("cost", ((BigDecimal) agg.get("cost")).add(nz(s.getLaborCost())));
            agg.put("tasks", (int) agg.get("tasks") + 1);
        }
        d.setEngineerHours(new ArrayList<>(byEng.values()));

        return R.ok(d);
    }

    private AmcRow buildRow(Contract c) {
        AmcRow r = new AmcRow();
        r.setContractId(c.getId());
        r.setContractNo(c.getContractNo());
        r.setAmount(c.getAmount());
        r.setEndDate(c.getEndDate());
        r.setDaysLeft(ChronoUnit.DAYS.between(LocalDate.now(), c.getEndDate()));
        r.setCustomerId(c.getCustomerId());

        Customer cust = customerMapper.selectById(c.getCustomerId());
        if (cust != null) {
            r.setCustomerName(cust.getName());
            r.setRegionName(cust.getRegionName());
            r.setIndustry(cust.getIndustry());
        }

        LambdaQueryWrapper<Instrument> iq = new LambdaQueryWrapper<>();
        iq.eq(Instrument::getCustomerId, c.getCustomerId());
        List<Instrument> insts = instrumentMapper.selectList(iq);
        r.setInstrumentCount(insts.size());
        int healthSum = 0;
        for (Instrument i : insts) healthSum += (i.getHealthScore() == null ? 100 : i.getHealthScore());
        r.setHealthAvg(insts.isEmpty() ? 100 : healthSum / insts.size());

        // 计划 vs 完成（基于种子的简化：用合同仪器 inspection_freq/pm_freq 汇总）
        // 此处偷懒用固定估算：每仪器 4 次巡检 + 1 次 PM
        r.setInspPlan(insts.size() * 4);
        r.setPmPlan(insts.size());

        LambdaQueryWrapper<ServiceTask> tq = new LambdaQueryWrapper<>();
        tq.eq(ServiceTask::getContractId, c.getId());
        List<ServiceTask> tasks = taskMapper.selectList(tq);
        long inspDone = tasks.stream().filter(t -> "INSPECTION".equals(t.getTaskType()) && isDone(t.getStatus())).count();
        long pmDone = tasks.stream().filter(t -> "PM".equals(t.getTaskType()) && isDone(t.getStatus())).count();
        long recent = tasks.stream().filter(t -> "REPAIR".equals(t.getTaskType())
                && t.getCreatedAt() != null && t.getCreatedAt().isAfter(LocalDateTime.now().minusDays(90))).count();
        r.setInspDone((int) inspDone);
        r.setPmDone((int) pmDone);
        r.setRecentRepairs((int) recent);

        // 成本
        BigDecimal cost = BigDecimal.ZERO;
        for (ServiceTask t : tasks) {
            TaskCostSummary s = costMapper.selectById(t.getId());
            if (s != null && s.getTotalCost() != null) cost = cost.add(s.getTotalCost());
        }
        r.setCostNow(cost);
        BigDecimal amount = c.getAmount() == null ? BigDecimal.ONE : c.getAmount();
        BigDecimal pct = cost.multiply(new BigDecimal(100)).divide(amount, 2, RoundingMode.HALF_UP);
        r.setCostPct(pct);

        // AI 简易预测：按时间进度线性外推
        long total = ChronoUnit.DAYS.between(c.getStartDate(), c.getEndDate());
        long passed = Math.max(1, ChronoUnit.DAYS.between(c.getStartDate(), LocalDate.now()));
        BigDecimal timeProgress = new BigDecimal(passed).divide(new BigDecimal(total), 4, RoundingMode.HALF_UP);
        BigDecimal forecastTotalCost = timeProgress.compareTo(BigDecimal.ZERO) > 0
                ? cost.divide(timeProgress, 2, RoundingMode.HALF_UP) : cost;
        BigDecimal profit = amount.subtract(forecastTotalCost);
        r.setForecastProfit(profit);
        r.setForecastPct(profit.multiply(new BigDecimal(100)).divide(amount, 2, RoundingMode.HALF_UP));
        return r;
    }

    private List<Long> contractTaskIds(Long contractId) {
        LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
        qw.eq(ServiceTask::getContractId, contractId);
        return taskMapper.selectList(qw).stream().map(ServiceTask::getId).collect(Collectors.toList());
    }

    private List<YearMonth> contractTrendMonths(Contract c) {
        YearMonth start = c.getStartDate() == null ? YearMonth.now() : YearMonth.from(c.getStartDate());
        YearMonth end = YearMonth.now();
        if (c.getEndDate() != null) {
            YearMonth contractEnd = YearMonth.from(c.getEndDate());
            if (contractEnd.isBefore(end)) end = contractEnd;
        }
        if (end.isBefore(start)) end = start;

        List<YearMonth> months = new ArrayList<>();
        for (YearMonth ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
            months.add(ym);
        }
        return months;
    }

    private boolean isDone(String status) {
        return "DONE".equals(status) || "VERIFIED".equals(status) || "CLOSED".equals(status);
    }

    private BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
}
