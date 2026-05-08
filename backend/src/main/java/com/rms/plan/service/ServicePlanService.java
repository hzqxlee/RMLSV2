package com.rms.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.AuthContext;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.contract.entity.Contract;
import com.rms.contract.entity.ContractInstrument;
import com.rms.contract.mapper.ContractInstrumentMapper;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.plan.controller.ServicePlanController.PlanVO;
import com.rms.plan.entity.ServicePlan;
import com.rms.plan.mapper.ServicePlanMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ServicePlanService {

    private final ServicePlanMapper planMapper;
    private final ContractMapper contractMapper;
    private final ContractInstrumentMapper contractInstrumentMapper;
    private final CustomerMapper customerMapper;
    private final InstrumentMapper instrumentMapper;
    private final EngineerMapper engineerMapper;
    private final ServiceTaskMapper taskMapper;

    private static final AtomicLong PLAN_TASK_SEQ = new AtomicLong(100);

    /**
     * 带过滤的分页查询
     */
    public PageResult<PlanVO> list(LocalDate from, LocalDate to, String status,
                                    Long engineerId, Long contractId, int page, int size) {
        LambdaQueryWrapper<ServicePlan> qw = new LambdaQueryWrapper<>();
        if (from != null) qw.ge(ServicePlan::getPlannedDate, from);
        if (to != null) qw.le(ServicePlan::getPlannedDate, to);
        if (StringUtils.hasText(status)) {
            if (status.contains(",")) {
                qw.in(ServicePlan::getStatus, (Object[]) status.split(","));
            } else {
                qw.eq(ServicePlan::getStatus, status);
            }
        }
        if (engineerId != null) qw.eq(ServicePlan::getScheduledEngineerId, engineerId);
        if (contractId != null) qw.eq(ServicePlan::getContractId, contractId);
        qw.orderByAsc(ServicePlan::getPlannedDate);

        Page<ServicePlan> pageObj = new Page<>(page, size);
        Page<ServicePlan> result = planMapper.selectPage(pageObj, qw);
        List<PlanVO> voList = toVOList(result.getRecords());
        return PageResult.of(result.getTotal(), voList);
    }

    /**
     * 分配工程师
     */
    public void assignEngineer(Long planId, Long engineerId) {
        ServicePlan plan = planMapper.selectById(planId);
        if (plan == null) throw BizException.of(404, "计划不存在");
        if (!"PENDING".equals(plan.getStatus())) {
            throw BizException.of(400, "只能为 PENDING 状态的计划分配工程师");
        }
        plan.setScheduledEngineerId(engineerId);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    /**
     * 核心方法：从计划生成任务
     */
    @Transactional
    public Long generateTask(Long planId) {
        ServicePlan plan = planMapper.selectById(planId);
        if (plan == null) throw BizException.of(404, "计划不存在");
        if (!"PENDING".equals(plan.getStatus())) {
            throw BizException.of(400, "只能从 PENDING 状态生成任务");
        }

        // 查 contract_instrument 获取服务条款
        ContractInstrument ci = contractInstrumentMapper.selectOne(
                new LambdaQueryWrapper<ContractInstrument>()
                        .eq(ContractInstrument::getContractId, plan.getContractId())
                        .eq(ContractInstrument::getInstrumentId, plan.getInstrumentId()));
        if (ci == null) throw BizException.of(400, "未找到合同仪器配置");

        // 查 contract 获取 customerId
        Contract contract = contractMapper.selectById(plan.getContractId());
        if (contract == null) throw BizException.of(400, "合同不存在");

        // 创建 ServiceTask
        ServiceTask task = new ServiceTask();
        task.setTaskNo(generateTaskNo());
        task.setTaskType(plan.getPlanType());
        task.setSource("PLAN");
        task.setSourceRef(String.valueOf(planId));
        task.setContractId(plan.getContractId());
        task.setCustomerId(contract.getCustomerId());
        task.setInstrumentId(plan.getInstrumentId());
        String faultDesc = "INSPECTION".equals(plan.getPlanType())
                ? ci.getInspectionReq() : ci.getPmReq();
        if (!StringUtils.hasText(faultDesc)) {
            faultDesc = "INSPECTION".equals(plan.getPlanType()) ? "Quarterly inspection" : "Annual preventive maintenance";
        }
        task.setFaultDesc(faultDesc);
        task.setPriority("NORMAL");
        task.setIsFree(1);
        task.setStatus("NEW");

        if (plan.getScheduledEngineerId() != null) {
            task.setPrimaryEngineerId(plan.getScheduledEngineerId());
            task.setStatus("DISPATCHED");
        }

        var me = AuthContext.current();
        if (me != null) task.setCreatedBy(me.id());

        // SLA
        LocalDateTime now = LocalDateTime.now();
        task.setSlaArriveDeadline(now.plusHours(24));
        task.setTotalCost(java.math.BigDecimal.ZERO);

        taskMapper.insert(task);

        // 更新 plan
        plan.setTaskId(task.getId());
        plan.setStatus("SCHEDULED");
        plan.setActualDate(LocalDate.now());
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);

        return task.getId();
    }

    /**
     * 批量生成任务
     */
    @Transactional
    public List<Long> batchGenerateTasks(List<Long> planIds) {
        List<Long> taskIds = new ArrayList<>();
        for (Long planId : planIds) {
            ServicePlan plan = planMapper.selectById(planId);
            if (plan != null && "PENDING".equals(plan.getStatus())) {
                taskIds.add(generateTask(planId));
            }
        }
        return taskIds;
    }

    /**
     * 跳过计划
     */
    public void skipPlan(Long planId, String reason) {
        ServicePlan plan = planMapper.selectById(planId);
        if (plan == null) throw BizException.of(404, "计划不存在");
        if (!"PENDING".equals(plan.getStatus())) {
            throw BizException.of(400, "只能跳过 PENDING 状态的计划");
        }
        plan.setStatus("SKIPPED");
        plan.setSkipReason(reason);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    /**
     * 改期（必须在执行窗口内）
     */
    public void reschedulePlan(Long planId, LocalDate newDate) {
        ServicePlan plan = planMapper.selectById(planId);
        if (plan == null) throw BizException.of(404, "计划不存在");
        if (!"PENDING".equals(plan.getStatus())) {
            throw BizException.of(400, "只能改期 PENDING 状态的计划");
        }
        if (plan.getExecutionWindowStart() != null && newDate.isBefore(plan.getExecutionWindowStart())) {
            throw BizException.of(400, "新日期不能早于执行窗口开始日期");
        }
        if (plan.getExecutionWindowEnd() != null && newDate.isAfter(plan.getExecutionWindowEnd())) {
            throw BizException.of(400, "新日期不能晚于执行窗口结束日期");
        }
        plan.setPlannedDate(newDate);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    /**
     * 标记完成（由任务完成时回调）
     */
    public void markDone(Long planId, Long taskId) {
        ServicePlan plan = planMapper.selectById(planId);
        if (plan == null) return;
        plan.setStatus("DONE");
        plan.setTaskId(taskId);
        plan.setActualDate(LocalDate.now());
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    public void markCancelled(Long planId, Long taskId, String reason) {
        ServicePlan plan = planMapper.selectById(planId);
        if (plan == null || "DONE".equals(plan.getStatus()) || "SKIPPED".equals(plan.getStatus())) return;
        plan.setStatus("CANCELLED");
        plan.setTaskId(taskId);
        plan.setSkipReason(reason);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    /**
     * 获取工程师未来 N 天的计划
     */
    public List<PlanVO> getUpcomingByEngineer(Long engineerId, int days) {
        LocalDate from = LocalDate.now();
        LocalDate to = from.plusDays(days);
        LambdaQueryWrapper<ServicePlan> qw = new LambdaQueryWrapper<ServicePlan>()
                .eq(ServicePlan::getScheduledEngineerId, engineerId)
                .in(ServicePlan::getStatus, "PENDING", "SCHEDULED")
                .ge(ServicePlan::getPlannedDate, from)
                .le(ServicePlan::getPlannedDate, to)
                .orderByAsc(ServicePlan::getPlannedDate);
        return toVOList(planMapper.selectList(qw));
    }

    private List<PlanVO> toVOList(List<ServicePlan> plans) {
        if (plans.isEmpty()) return List.of();

        // Collect all contract IDs, then batch-load contracts + their customers
        List<Long> contractIds = plans.stream().map(ServicePlan::getContractId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Contract> contractMap = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream().collect(Collectors.toMap(Contract::getId, c -> c, (a, b) -> a));
        List<Long> customerIds = contractMap.values().stream().map(Contract::getCustomerId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Customer> customerMap = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream().collect(Collectors.toMap(Customer::getId, c -> c, (a, b) -> a));

        List<Long> instrumentIds = plans.stream().map(ServicePlan::getInstrumentId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Instrument> instrumentMap = instrumentIds.isEmpty() ? Map.of()
                : instrumentMapper.selectBatchIds(instrumentIds).stream().collect(Collectors.toMap(Instrument::getId, i -> i, (a, b) -> a));

        List<Long> engineerIds = plans.stream().map(ServicePlan::getScheduledEngineerId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Engineer> engineerMap = engineerIds.isEmpty() ? Map.of()
                : engineerMapper.selectBatchIds(engineerIds).stream().collect(Collectors.toMap(Engineer::getId, e -> e, (a, b) -> a));

        List<Long> taskIds = plans.stream().map(ServicePlan::getTaskId).filter(Objects::nonNull).distinct().toList();
        Map<Long, ServiceTask> taskMap = taskIds.isEmpty() ? Map.of()
                : taskMapper.selectBatchIds(taskIds).stream().collect(Collectors.toMap(ServiceTask::getId, t -> t, (a, b) -> a));

        return plans.stream().map(p -> toVO(p, contractMap, customerMap, instrumentMap, engineerMap, taskMap)).toList();
    }

    private PlanVO toVO(ServicePlan p,
                        Map<Long, Contract> contractMap,
                        Map<Long, Customer> customerMap,
                        Map<Long, Instrument> instrumentMap,
                        Map<Long, Engineer> engineerMap,
                        Map<Long, ServiceTask> taskMap) {
        PlanVO v = new PlanVO();
        v.setId(p.getId());
        v.setContractId(p.getContractId());
        v.setInstrumentId(p.getInstrumentId());
        v.setPlanType(p.getPlanType());
        v.setPlannedDate(p.getPlannedDate());
        v.setStatus(p.getStatus());
        v.setScheduledEngineerId(p.getScheduledEngineerId());
        v.setTaskId(p.getTaskId());
        v.setExecutionWindowStart(p.getExecutionWindowStart());
        v.setExecutionWindowEnd(p.getExecutionWindowEnd());

        Contract c = p.getContractId() != null ? contractMap.get(p.getContractId()) : null;
        if (c != null) {
            v.setContractNo(c.getContractNo());
            v.setCustomerId(c.getCustomerId());
            Customer cust = c.getCustomerId() != null ? customerMap.get(c.getCustomerId()) : null;
            if (cust != null) v.setCustomerName(cust.getShortName() != null ? cust.getShortName() : cust.getName());
        }
        Instrument i = p.getInstrumentId() != null ? instrumentMap.get(p.getInstrumentId()) : null;
        if (i != null) v.setInstrumentLabel(i.getBrand() + " " + i.getModel());
        Engineer e = p.getScheduledEngineerId() != null ? engineerMap.get(p.getScheduledEngineerId()) : null;
        if (e != null) v.setScheduledEngineerName(e.getRealName());
        ServiceTask t = p.getTaskId() != null ? taskMap.get(p.getTaskId()) : null;
        if (t != null) v.setTaskNo(t.getTaskNo());
        return v;
    }

    private String generateTaskNo() {
        String prefix = "T-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMM"));
        return prefix + "-" + String.format("%03d", PLAN_TASK_SEQ.getAndIncrement());
    }
}
