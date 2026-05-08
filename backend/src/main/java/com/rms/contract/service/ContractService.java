package com.rms.contract.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.contract.ContractType;
import com.rms.contract.entity.Contract;
import com.rms.contract.entity.ContractInstrument;
import com.rms.contract.mapper.ContractInstrumentMapper;
import com.rms.contract.mapper.ContractMapper;
import com.rms.plan.entity.Holiday;
import com.rms.plan.entity.ServicePlan;
import com.rms.plan.mapper.HolidayMapper;
import com.rms.plan.mapper.ServicePlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
public class ContractService {

    private final ContractMapper mapper;
    private final ContractInstrumentMapper contractInstrumentMapper;
    private final ServicePlanMapper servicePlanMapper;
    private final HolidayMapper holidayMapper;
    private static final AtomicInteger SEQ = new AtomicInteger(1);

    public PageResult<Contract> page(String type, String status, Long customerId, String keyword, int page, int size) {
        LambdaQueryWrapper<Contract> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(type)) qw.eq(Contract::getContractType, type);
        if (StringUtils.hasText(status)) qw.eq(Contract::getStatus, status);
        if (customerId != null) qw.eq(Contract::getCustomerId, customerId);
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(Contract::getContractNo, keyword));
        }
        qw.orderByDesc(Contract::getId);

        Page<Contract> p = new Page<>(page, size);
        Page<Contract> result = mapper.selectPage(p, qw);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    public Contract getById(Long id) {
        Contract c = mapper.selectById(id);
        if (c == null) throw BizException.of(404, "合同不存在");
        return c;
    }

    private static final java.util.Set<Integer> ALLOWED_WARRANTY_MONTHS =
            java.util.Set.of(1, 2, 3, 6, 9, 12, 18, 24, 36);

    @Transactional
    public Long create(Contract contract) {
        if (contract.getCustomerId() == null) throw BizException.of(400, "客户不能为空");
        if (!StringUtils.hasText(contract.getContractType())) throw BizException.of(400, "合同类型不能为空");
        if (contract.getAmount() == null) throw BizException.of(400, "合同金额不能为空");

        boolean isAmc = ContractType.isAmc(contract.getContractType());
        boolean isRepair = ContractType.isRepair(contract.getContractType());
        if (isAmc) {
            if (contract.getStartDate() == null || contract.getEndDate() == null)
                throw BizException.of(400, "包年维保合同起止日期不能为空");
            if (!contract.getEndDate().isAfter(contract.getStartDate()))
                throw BizException.of(400, "结束日期必须晚于开始日期");
        } else if (contract.getStartDate() != null && contract.getEndDate() != null
                && !contract.getEndDate().isAfter(contract.getStartDate())) {
            throw BizException.of(400, "结束日期必须晚于开始日期");
        }
        if (isRepair) {
            if (contract.getWarrantyMonths() == null) contract.setWarrantyMonths(6);
            if (!ALLOWED_WARRANTY_MONTHS.contains(contract.getWarrantyMonths())) {
                throw BizException.of(400, "维修质保期必须是 1/2/3/6/9/12/18/24/36 月之一");
            }
        } else {
            // AMC / RELOCATION 不用维修质保字段
            contract.setWarrantyMonths(null);
        }

        LocalDate seed = contract.getStartDate() != null ? contract.getStartDate()
                : contract.getSignedDate() != null ? contract.getSignedDate()
                : LocalDate.now();
        contract.setContractNo(generateContractNo(seed));
        if (!StringUtils.hasText(contract.getStatus())) contract.setStatus("DRAFT");
        if (!StringUtils.hasText(contract.getReportCycle())) contract.setReportCycle("QUARTERLY");
        mapper.insert(contract);
        return contract.getId();
    }

    /**
     * 更新合同可编辑字段。保护：contractNo / customerId / status 不能通过此接口改动；
     * 合同已终止 → 彻底拒绝；已履约（ACTIVE）→ 只允许改 remark / paymentTerms / reportCycle 等软字段，
     * 不动 amount / 起止日期（那需要走终止+重签的流程）。
     */
    @Transactional
    public void update(Long id, Contract patch) {
        Contract old = getById(id);
        if ("TERMINATED".equals(old.getStatus())) throw BizException.of(400, "已终止的合同不可编辑");

        boolean isActive = "ACTIVE".equals(old.getStatus());
        boolean isRepair = ContractType.isRepair(old.getContractType());
        boolean isAmc = ContractType.isAmc(old.getContractType());

        if (patch.getRemark() != null) old.setRemark(patch.getRemark());
        if (patch.getPaymentTerms() != null) old.setPaymentTerms(patch.getPaymentTerms());
        if (patch.getReportCycle() != null) old.setReportCycle(patch.getReportCycle());
        if (patch.getSignedDate() != null) old.setSignedDate(patch.getSignedDate());

        if (!isActive) {
            // DRAFT / PENDING_APPROVAL 才允许改硬字段
            if (patch.getAmount() != null) old.setAmount(patch.getAmount());
            if (patch.getStartDate() != null) old.setStartDate(patch.getStartDate());
            if (patch.getEndDate() != null) old.setEndDate(patch.getEndDate());
            if (isRepair && patch.getWarrantyMonths() != null) {
                if (!ALLOWED_WARRANTY_MONTHS.contains(patch.getWarrantyMonths())) {
                    throw BizException.of(400, "维修质保期必须是 1/2/3/6/9/12/18/24/36 月之一");
                }
                old.setWarrantyMonths(patch.getWarrantyMonths());
            }
            if (isAmc) {
                if (old.getStartDate() == null || old.getEndDate() == null)
                    throw BizException.of(400, "包年维保合同起止日期不能为空");
                if (!old.getEndDate().isAfter(old.getStartDate()))
                    throw BizException.of(400, "结束日期必须晚于开始日期");
            } else if (old.getStartDate() != null && old.getEndDate() != null
                    && !old.getEndDate().isAfter(old.getStartDate())) {
                throw BizException.of(400, "结束日期必须晚于开始日期");
            }
        }
        mapper.updateById(old);
    }

    @Transactional
    public void approve(Long id, Long approverId) {
        Contract c = getById(id);
        if (!"PENDING_APPROVAL".equals(c.getStatus()) && !"DRAFT".equals(c.getStatus())) {
            throw BizException.of(400, "当前状态不允许审批");
        }
        c.setStatus("ACTIVE");
        c.setApprovedBy(approverId);
        c.setApprovedAt(LocalDateTime.now());
        mapper.updateById(c);
        generatePlansForContract(c);
    }

    private void generatePlansForContract(Contract contract) {
        if (!ContractType.isAmc(contract.getContractType())) {
            return;
        }
        if (contract.getStartDate() == null || contract.getEndDate() == null) {
            throw BizException.of(400, "包年维保合同起止日期不能为空");
        }

        List<ContractInstrument> instruments = contractInstrumentMapper.selectList(
                new LambdaQueryWrapper<ContractInstrument>()
                        .eq(ContractInstrument::getContractId, contract.getId()));
        if (instruments.isEmpty()) {
            throw BizException.of(400, "包年维保合同至少需要绑定一台仪器");
        }
        for (ContractInstrument item : instruments) {
            if (item.getInspectionFreq() == null || item.getInspectionFreq() <= 0
                    || item.getPmFreq() == null || item.getPmFreq() <= 0) {
                throw BizException.of(400, "包年维保合同仪器必须配置巡检和 PM 频次");
            }
        }

        Long existingPlans = servicePlanMapper.selectCount(
                new LambdaQueryWrapper<ServicePlan>()
                        .eq(ServicePlan::getContractId, contract.getId())
                        .in(ServicePlan::getStatus, "PENDING", "SCHEDULED"));
        if (existingPlans != null && existingPlans > 0) {
            return;
        }

        for (ContractInstrument item : instruments) {
            insertSpreadPlans(contract, item, "INSPECTION", item.getInspectionFreq(), false);
            insertSpreadPlans(contract, item, "PM", item.getPmFreq(), true);
        }
    }

    private void insertSpreadPlans(
            Contract contract,
            ContractInstrument item,
            String planType,
            Integer frequency,
            boolean avoidInspectionDates) {
        int count = frequency == null ? 0 : frequency;
        if (count <= 0) {
            return;
        }

        LocalDate start = contract.getStartDate();
        LocalDate end = contract.getEndDate();
        long spanDays = Math.max(1, ChronoUnit.DAYS.between(start, end));
        for (int seq = 1; seq <= count; seq++) {
            long offset = Math.round((double) spanDays * seq / (count + 1));
            LocalDate plannedDate = clampDate(start.plusDays(offset), start, end);
            plannedDate = avoidHoliday(plannedDate, start, end);
            if (avoidInspectionDates) {
                plannedDate = avoidNearbyInspection(contract.getId(), item.getInstrumentId(), plannedDate, start, end);
            }

            ServicePlan plan = new ServicePlan();
            plan.setContractId(contract.getId());
            plan.setInstrumentId(item.getInstrumentId());
            plan.setPlanType(planType);
            plan.setSequenceInYear(seq);
            plan.setPlannedDate(plannedDate);
            plan.setExecutionWindowStart(clampDate(plannedDate.minusDays(15), start, end));
            plan.setExecutionWindowEnd(clampDate(plannedDate.plusDays(15), start, end));
            plan.setStatus("PENDING");
            plan.setCreatedAt(LocalDateTime.now());
            servicePlanMapper.insert(plan);
        }
    }

    private LocalDate avoidNearbyInspection(
            Long contractId,
            Long instrumentId,
            LocalDate plannedDate,
            LocalDate start,
            LocalDate end) {
        LocalDate candidate = plannedDate;
        for (int i = 0; i < 10 && hasNearbyInspection(contractId, instrumentId, candidate); i++) {
            candidate = clampDate(candidate.plusDays(3), start, end);
            if (candidate.equals(end) && hasNearbyInspection(contractId, instrumentId, candidate)) {
                candidate = clampDate(plannedDate.minusDays(3), start, end);
            }
        }
        return candidate;
    }

    private boolean hasNearbyInspection(Long contractId, Long instrumentId, LocalDate date) {
        Long count = servicePlanMapper.selectCount(
                new LambdaQueryWrapper<ServicePlan>()
                        .eq(ServicePlan::getContractId, contractId)
                        .eq(ServicePlan::getInstrumentId, instrumentId)
                        .eq(ServicePlan::getPlanType, "INSPECTION")
                        .between(ServicePlan::getPlannedDate, date.minusDays(3), date.plusDays(3)));
        return count != null && count > 0;
    }

    private LocalDate avoidHoliday(LocalDate date, LocalDate start, LocalDate end) {
        // 加载该年的节假日（缓存友好，每年最多几十条）
        List<Holiday> holidays = holidayMapper.selectList(
                new LambdaQueryWrapper<Holiday>()
                        .eq(Holiday::getIsActive, 1)
                        .eq(Holiday::getHolidayYear, date.getYear()));
        if (holidays.isEmpty()) return date;
        java.util.Set<java.time.LocalDate> holidayDates = holidays.stream()
                .map(Holiday::getHolidayDate).collect(java.util.stream.Collectors.toSet());
        LocalDate candidate = date;
        for (int i = 0; i < 10 && holidayDates.contains(candidate); i++) {
            candidate = candidate.plusDays(1);
        }
        return clampDate(candidate, start, end);
    }

    private LocalDate clampDate(LocalDate date, LocalDate start, LocalDate end) {
        if (date.isBefore(start)) return start;
        if (date.isAfter(end)) return end;
        return date;
    }

    @Transactional
    public void terminate(Long id, String reason) {
        Contract c = getById(id);
        if (!"ACTIVE".equals(c.getStatus())) throw BizException.of(400, "仅 ACTIVE 合同可终止");
        c.setStatus("TERMINATED");
        c.setRemark((c.getRemark() == null ? "" : c.getRemark()) + "\n[终止原因] " + reason);
        mapper.updateById(c);

        // 取消该合同所有未完成的计划
        servicePlanMapper.update(null, new LambdaUpdateWrapper<ServicePlan>()
                .eq(ServicePlan::getContractId, c.getId())
                .in(ServicePlan::getStatus, "PENDING", "SCHEDULED")
                .set(ServicePlan::getStatus, "CANCELLED")
                .set(ServicePlan::getSkipReason, "合同终止: " + reason));
    }

    /** 重新生成计划:删除该合同所有 PENDING/SCHEDULED 计划后重新生成。 */
    @Transactional
    public void regeneratePlans(Long contractId) {
        Contract contract = getById(contractId);
        if (!ContractType.isAmc(contract.getContractType())) {
            throw BizException.of(400, "仅包年维保合同支持重新生成计划");
        }
        servicePlanMapper.delete(new LambdaQueryWrapper<ServicePlan>()
                .eq(ServicePlan::getContractId, contractId)
                .in(ServicePlan::getStatus, "PENDING", "SCHEDULED"));
        generatePlansForContract(contract);
    }

    /** 老板驳回审批:待审批 / 草稿状态下回退到 DRAFT,驳回原因追加到 remark。 */
    @Transactional
    public void reject(Long id, String reason) {
        Contract c = getById(id);
        String cur = c.getStatus();
        if (!"PENDING_APPROVAL".equals(cur) && !"DRAFT".equals(cur)) {
            throw BizException.of(400, "当前状态不可驳回(" + cur + ")");
        }
        c.setStatus("DRAFT");
        c.setRemark((c.getRemark() == null ? "" : c.getRemark()) + "\n[驳回] " + reason);
        mapper.updateById(c);
    }

    private String generateContractNo(LocalDate startDate) {
        String prefix = "HT" + startDate.format(DateTimeFormatter.ofPattern("yyMM"));
        return prefix + "-" + String.format("%04d", SEQ.getAndIncrement());
    }
}
