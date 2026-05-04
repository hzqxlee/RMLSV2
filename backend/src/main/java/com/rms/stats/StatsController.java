package com.rms.stats;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.auth.UserPrincipal;
import com.rms.common.BizException;
import com.rms.common.MapUtils;
import com.rms.common.R;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 数据看板聚合接口。一次性返回一页看板所需的全部数据，避免前端串行 6-8 个请求。
 * 数据量：政府客户场景下客户/合同/仪器均在 10^2 级，内存流式足够；如未来扩到 10^4+
 * 再拆成独立 SQL 聚合方法。
 */
@Slf4j
@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF})
public class StatsController {

    /** 看板一次性全加载的安全上限。单表超过这个数,说明该换 SQL 聚合路线了。 */
    private static final int DASHBOARD_LOAD_CAP = 5000;

    private final InstrumentMapper instrumentMapper;
    private final ContractMapper contractMapper;
    private final CustomerMapper customerMapper;
    private final ServiceTaskMapper taskMapper;
    private final EngineerMapper engineerMapper;

    /**
     * 个人看板：任何已登录用户都能调，返回"自己做过+将要做的事"。
     * 工程师用（菜单入口）；BOSS/STAFF 如果恰好也是工程师能看到自己经手的单子。
     */
    @GetMapping("/me")
    @RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
    public R<Map<String, Object>> myBoard() {
        UserPrincipal p = AuthContext.current();
        if (p == null) throw BizException.of(401, "未登录");
        Engineer engineer = engineerMapper.selectOne(
                new LambdaQueryWrapper<Engineer>().eq(Engineer::getUserId, p.id()));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("engineer", engineer);  // 可能为 null（非工程师角色的 BOSS/STAFF）
        if (engineer == null) {
            // 非工程师账号调 /stats/me：返回空壳，前端友好提示"只有工程师有个人看板"
            Map<String, Object> emptyKpi = new LinkedHashMap<>();
            emptyKpi.put("openCount", 0);
            emptyKpi.put("doneMonth", 0);
            emptyKpi.put("doneYear", 0);
            emptyKpi.put("avgHours", null);
            out.put("kpi", emptyKpi);
            out.put("upcomingTasks", List.of());
            out.put("recentDone", List.of());
            return R.ok(out);
        }
        Long eid = engineer.getId();
        out.put("kpi", MapUtils.toCamelKeys(List.of(taskMapper.myKpi(eid))).get(0));
        out.put("upcomingTasks", MapUtils.toCamelKeys(taskMapper.listMyOpen(eid)));
        out.put("recentDone", MapUtils.toCamelKeys(taskMapper.listMyRecentDone(eid)));
        return R.ok(out);
    }

    @GetMapping("/dashboard")
    public R<Map<String, Object>> dashboard() {
        // 硬上限保护:如果某张表破 5000,看板会非常慢且占内存,应改走 SQL 聚合 —— 此时先
        // 拒绝而不是让它默默跑崩。
        long instrumentCount = instrumentMapper.selectCount(null);
        long contractCount = contractMapper.selectCount(null);
        long customerCount = customerMapper.selectCount(null);
        if (instrumentCount > DASHBOARD_LOAD_CAP || contractCount > DASHBOARD_LOAD_CAP || customerCount > DASHBOARD_LOAD_CAP) {
            log.warn("dashboard over cap: instruments={}, contracts={}, customers={}; cap={}",
                    instrumentCount, contractCount, customerCount, DASHBOARD_LOAD_CAP);
            throw BizException.of(500, "数据量已超看板聚合上限,请联系工程排查");
        }
        List<Instrument> instruments = instrumentMapper.selectList(null);
        List<Contract> contracts = contractMapper.selectList(null);
        List<Customer> customers = customerMapper.selectList(null);
        LocalDate today = LocalDate.now();

        Map<Long, String> customerName = customers.stream().collect(Collectors.toMap(
                Customer::getId,
                c -> c.getShortName() != null && !c.getShortName().isBlank() ? c.getShortName() : c.getName(),
                (a, b) -> a));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kpi", buildKpi(instruments, contracts, today));
        out.put("contractByType", buildContractByType(contracts));
        out.put("instrumentHealth", buildInstrumentHealth(instruments));
        out.put("monthlyTrend", buildMonthlyTrend(contracts, today));
        out.put("expiringContracts", buildExpiringContracts(contracts, customerName, today));
        out.put("lowHealthInstruments", buildLowHealthInstruments(instruments, customerName));
        out.put("uncoveredCustomers", buildUncoveredCustomers(customers, contracts, instruments));
        return R.ok(out);
    }

    private Map<String, Object> buildKpi(List<Instrument> instruments, List<Contract> contracts, LocalDate today) {
        // 权威口径：JOIN contract_instrument + contract(AMC/ACTIVE/在有效期)。不读
        // instrument.warranty_status 那个没人回写的冗余字段（seed 全是 NULL）。
        long amcCovered = instrumentMapper.countInWarrantyGlobal();
        long repairWarranty = instrumentMapper.countRepairWarrantyGlobal();
        long covered = amcCovered + repairWarranty;  // 互斥，可相加
        long active = contracts.stream().filter(c -> "ACTIVE".equals(c.getStatus())).count();
        BigDecimal activeAmount = contracts.stream()
                .filter(c -> "ACTIVE".equals(c.getStatus()))
                .map(c -> c.getAmount() == null ? BigDecimal.ZERO : c.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int year = today.getYear();
        BigDecimal ytd = contracts.stream()
                .filter(c -> c.getStartDate() != null && c.getStartDate().getYear() == year)
                .map(c -> c.getAmount() == null ? BigDecimal.ZERO : c.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("instrumentTotal", instruments.size());
        kpi.put("amcCoveredCount", amcCovered);
        kpi.put("repairWarrantyCount", repairWarranty);
        kpi.put("coveredCount", covered);  // 两种覆盖合计
        kpi.put("coveredRate", instruments.isEmpty() ? 0.0 : ((double) covered / instruments.size()));
        kpi.put("amcCoveredRate", instruments.isEmpty() ? 0.0 : ((double) amcCovered / instruments.size()));
        kpi.put("activeContractCount", active);
        kpi.put("activeContractAmount", activeAmount);
        kpi.put("contractAmountYtd", ytd);
        return kpi;
    }

    private List<Map<String, Object>> buildContractByType(List<Contract> contracts) {
        Map<String, List<Contract>> grouped = contracts.stream()
                .filter(c -> "ACTIVE".equals(c.getStatus()) && c.getContractType() != null)
                .collect(Collectors.groupingBy(Contract::getContractType));
        List<Map<String, Object>> result = new ArrayList<>();
        for (String t : List.of("AMC", "REPAIR", "RELOCATION")) {
            List<Contract> list = grouped.getOrDefault(t, Collections.emptyList());
            BigDecimal amount = list.stream()
                    .map(c -> c.getAmount() == null ? BigDecimal.ZERO : c.getAmount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", t);
            item.put("count", list.size());
            item.put("amount", amount);
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> buildInstrumentHealth(List<Instrument> instruments) {
        long healthy = instruments.stream().filter(i -> i.getHealthScore() != null && i.getHealthScore() >= 80).count();
        long warn = instruments.stream().filter(i -> i.getHealthScore() != null && i.getHealthScore() >= 60 && i.getHealthScore() < 80).count();
        long critical = instruments.stream().filter(i -> i.getHealthScore() == null || i.getHealthScore() < 60).count();
        return List.of(
                Map.of("band", "HEALTHY", "count", healthy),
                Map.of("band", "WARN", "count", warn),
                Map.of("band", "CRITICAL", "count", critical)
        );
    }

    private List<Map<String, Object>> buildMonthlyTrend(List<Contract> contracts, LocalDate today) {
        List<Map<String, Object>> monthly = new ArrayList<>();
        LocalDate start = today.withDayOfMonth(1).minusMonths(11);
        for (int i = 0; i < 12; i++) {
            LocalDate monthStart = start.plusMonths(i);
            LocalDate monthEnd = monthStart.plusMonths(1);
            long signed = contracts.stream().filter(c -> c.getStartDate() != null
                    && !c.getStartDate().isBefore(monthStart) && c.getStartDate().isBefore(monthEnd)).count();
            BigDecimal signedAmount = contracts.stream().filter(c -> c.getStartDate() != null
                    && !c.getStartDate().isBefore(monthStart) && c.getStartDate().isBefore(monthEnd))
                    .map(c -> c.getAmount() == null ? BigDecimal.ZERO : c.getAmount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            long expiring = contracts.stream().filter(c -> c.getEndDate() != null
                    && !c.getEndDate().isBefore(monthStart) && c.getEndDate().isBefore(monthEnd)).count();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("month", String.format("%04d-%02d", monthStart.getYear(), monthStart.getMonthValue()));
            m.put("signed", signed);
            m.put("signedAmount", signedAmount);
            m.put("expiring", expiring);
            monthly.add(m);
        }
        return monthly;
    }

    private List<Map<String, Object>> buildExpiringContracts(List<Contract> contracts, Map<Long, String> customerName, LocalDate today) {
        LocalDate deadline = today.plusDays(30);
        return contracts.stream()
                .filter(c -> "ACTIVE".equals(c.getStatus()) && c.getEndDate() != null
                        && !c.getEndDate().isBefore(today) && !c.getEndDate().isAfter(deadline))
                .sorted(Comparator.comparing(Contract::getEndDate))
                .limit(10)
                .map(c -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", c.getId());
                    item.put("contractNo", c.getContractNo());
                    item.put("contractType", c.getContractType());
                    item.put("customerName", customerName.getOrDefault(c.getCustomerId(), "—"));
                    item.put("endDate", c.getEndDate());
                    item.put("daysLeft", ChronoUnit.DAYS.between(today, c.getEndDate()));
                    item.put("amount", c.getAmount());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildLowHealthInstruments(List<Instrument> instruments, Map<Long, String> customerName) {
        return instruments.stream()
                .filter(i -> i.getHealthScore() != null && i.getHealthScore() < 60)
                .sorted(Comparator.comparingInt(Instrument::getHealthScore))
                .limit(10)
                .map(i -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", i.getId());
                    item.put("qrCode", i.getQrCode());
                    item.put("brand", i.getBrand());
                    item.put("model", i.getModel());
                    item.put("customerName", customerName.getOrDefault(i.getCustomerId(), "—"));
                    item.put("healthScore", i.getHealthScore());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildUncoveredCustomers(List<Customer> customers, List<Contract> contracts, List<Instrument> instruments) {
        Set<Long> covered = contracts.stream()
                .filter(c -> "ACTIVE".equals(c.getStatus()) && c.getCustomerId() != null)
                .map(Contract::getCustomerId)
                .collect(Collectors.toSet());
        Map<Long, Long> instrumentCountByCustomer = instruments.stream()
                .filter(i -> i.getCustomerId() != null)
                .collect(Collectors.groupingBy(Instrument::getCustomerId, Collectors.counting()));
        return customers.stream()
                .filter(c -> !covered.contains(c.getId()))
                .filter(c -> instrumentCountByCustomer.getOrDefault(c.getId(), 0L) > 0)
                .sorted((a, b) -> Long.compare(
                        instrumentCountByCustomer.getOrDefault(b.getId(), 0L),
                        instrumentCountByCustomer.getOrDefault(a.getId(), 0L)))
                .limit(10)
                .map(c -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", c.getId());
                    item.put("name", c.getName());
                    item.put("shortName", c.getShortName());
                    item.put("regionName", c.getRegionName());
                    item.put("industry", c.getIndustry());
                    item.put("instrumentCount", instrumentCountByCustomer.getOrDefault(c.getId(), 0L));
                    return item;
                })
                .collect(Collectors.toList());
    }
}
