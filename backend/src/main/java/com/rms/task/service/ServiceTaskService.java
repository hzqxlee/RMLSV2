package com.rms.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.AuthContext;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.mapper.InstrumentMapper;
import com.rms.plan.service.ServicePlanService;
import com.rms.task.dto.TaskListVO;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.rms.cost.entity.TaskTimesheet;
import com.rms.cost.mapper.TimesheetMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ServiceTaskService {

    private final ServiceTaskMapper mapper;
    private final CustomerMapper customerMapper;
    private final InstrumentMapper instrumentMapper;
    private final ContractMapper contractMapper;
    private final EngineerMapper engineerMapper;
    private final TimesheetMapper timesheetMapper;
    private final TaskAccessService taskAccessService;
    private final ServicePlanService servicePlanService;

    private static final AtomicLong SEQ = new AtomicLong(100);

    public PageResult<TaskListVO> page(String status, String type, String keyword, Long customerId, Long engineerId, Long instrumentId, LocalDate from, LocalDate to, int page, int size) {
        LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(ServiceTask::getStatus, status);
        if (StringUtils.hasText(type)) qw.eq(ServiceTask::getTaskType, type);
        if (customerId != null) qw.eq(ServiceTask::getCustomerId, customerId);
        Long myEngineerId = taskAccessService.currentEngineerIdIfEngineerOnly();
        if (myEngineerId != null) {
            filterByAssignedEngineer(qw, myEngineerId);
        } else if (engineerId != null) {
            filterByAssignedEngineer(qw, engineerId);
        }
        if (instrumentId != null) qw.eq(ServiceTask::getInstrumentId, instrumentId);
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(ServiceTask::getTaskNo, keyword).or().like(ServiceTask::getFaultDesc, keyword));
        }
        if (from != null || to != null) applyCalendarRange(qw, from, to);
        qw.orderByDesc(ServiceTask::getId);

        Page<ServiceTask> p = new Page<>(page, size);
        Page<ServiceTask> result = mapper.selectPage(p, qw);

        List<TaskListVO> list = toVOList(result.getRecords());
        return PageResult.of(result.getTotal(), list);
    }

    private void applyCalendarRange(LambdaQueryWrapper<ServiceTask> qw, LocalDate from, LocalDate to) {
        LocalDateTime start = (from == null ? LocalDate.of(1970, 1, 1) : from).atStartOfDay();
        LocalDateTime endExclusive = (to == null ? LocalDate.of(2999, 12, 31) : to.plusDays(1)).atStartOfDay();
        qw.and(w -> w
                .and(x -> x.isNotNull(ServiceTask::getExpectedArriveAt)
                        .ge(ServiceTask::getExpectedArriveAt, start)
                        .lt(ServiceTask::getExpectedArriveAt, endExclusive))
                .or(x -> x.isNull(ServiceTask::getExpectedArriveAt)
                        .ge(ServiceTask::getCreatedAt, start)
                        .lt(ServiceTask::getCreatedAt, endExclusive)));
    }

    public Map<String, List<TaskListVO>> kanban() {
        List<String> statuses = List.of("NEW", "DISPATCHED", "EN_ROUTE", "ONSITE", "DIAGNOSED", "QUOTING", "REPAIRING", "DONE", "VERIFIED", "CLOSED", "CANCELLED");
        Map<String, List<TaskListVO>> map = new LinkedHashMap<>();
        for (String s : statuses) {
            LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
            qw.eq(ServiceTask::getStatus, s);
            applyEngineerFilter(qw);
            qw.orderByDesc(ServiceTask::getId).last("LIMIT 50");
            map.put(s, toVOList(mapper.selectList(qw)));
        }
        return map;
    }

    public TaskListVO getDetail(Long id) {
        ServiceTask t = mapper.selectById(id);
        if (t == null) throw BizException.of(404, "任务不存在");
        assertEngineerCanAccess(t);
        return toVOList(List.of(t)).get(0);
    }

    /** ENGINEER 仅看到主修或协作工程师包含自己的任务；BOSS/STAFF 无限制。 */
    private void applyEngineerFilter(LambdaQueryWrapper<ServiceTask> qw) {
        Long myEngineerId = taskAccessService.currentEngineerIdIfEngineerOnly();
        if (myEngineerId != null) filterByAssignedEngineer(qw, myEngineerId);
    }

    private void filterByAssignedEngineer(LambdaQueryWrapper<ServiceTask> qw, Long engineerId) {
        qw.and(w -> w.eq(ServiceTask::getPrimaryEngineerId, engineerId)
                .or()
                .inSql(ServiceTask::getId,
                        "SELECT te.task_id FROM task_engineer te WHERE te.engineer_id = " + engineerId));
    }

    private void assertEngineerCanAccess(ServiceTask t) {
        taskAccessService.assertCanAccess(t);
    }

    /** 返回当前 ENGINEER-only 用户对应的 engineer.id；其他角色（或登录未开）返回 null 表不过滤。 */
    private Long currentEngineerIdIfEngineerOnly() {
        return taskAccessService.currentEngineerIdIfEngineerOnly();
    }

    public void assertCanAccessTask(Long taskId) {
        taskAccessService.requireCanAccess(taskId);
    }

    public ServiceTask getRawById(Long id) {
        ServiceTask t = mapper.selectById(id);
        if (t == null) throw BizException.of(404, "任务不存在");
        return t;
    }

    @Transactional
    public Long create(ServiceTask task) {
        if (task.getCustomerId() == null) throw BizException.of(400, "客户不能为空");
        if (!StringUtils.hasText(task.getTaskType())) throw BizException.of(400, "任务类型不能为空");
        if (!StringUtils.hasText(task.getFaultDesc())) throw BizException.of(400, "故障描述不能为空");

        task.setTaskNo(generateTaskNo());
        if (!StringUtils.hasText(task.getStatus())) task.setStatus("NEW");
        if (!StringUtils.hasText(task.getPriority())) task.setPriority("NORMAL");
        if (!StringUtils.hasText(task.getSource())) task.setSource("STAFF");
        if (task.getIsFree() == null) task.setIsFree(task.getContractId() != null ? 1 : 0);
        var me = AuthContext.current();
        if (me != null && task.getCreatedBy() == null) task.setCreatedBy(me.id());

        // Auto-fill SLA based on contract priority (simplified: fixed defaults)
        LocalDateTime now = LocalDateTime.now();
        if (task.getSlaArriveDeadline() == null) {
            int arriveHours = "URGENT".equals(task.getPriority()) ? 4 : ("CRITICAL".equals(task.getPriority()) ? 2 : 24);
            task.setSlaArriveDeadline(now.plusHours(arriveHours));
        }
        if (task.getTotalCost() == null) task.setTotalCost(java.math.BigDecimal.ZERO);

        mapper.insert(task);
        return task.getId();
    }

    /**
     * 编辑报修单：仅在 NEW/DISPATCHED 阶段允许；BOSS/STAFF 均可，ENGINEER 仅可改自己创建的。
     * 可改字段：faultDesc / priority / isFree / contractId / remark / expectedArriveAt。
     * 其他字段（taskNo/status/customerId/instrumentId/createdAt/…）不可改。
     */
    @Transactional
    public void update(Long id, ServiceTask patch) {
        ServiceTask t = getRawById(id);
        if (!"NEW".equals(t.getStatus()) && !"DISPATCHED".equals(t.getStatus())) {
            throw BizException.of(400, "仅待派工/已派工状态可修改报修内容，当前状态：" + t.getStatus());
        }
        // ENGINEER 身份仅能改自己创建的任务
        var me = AuthContext.current();
        if (AuthContext.isEngineerOnly()) {
            if (me == null || t.getCreatedBy() == null || !me.id().equals(t.getCreatedBy())) {
                throw BizException.of(403, "只能修改自己创建的报修");
            }
        }

        if (patch.getFaultDesc() != null && !patch.getFaultDesc().isBlank()) t.setFaultDesc(patch.getFaultDesc());
        if (StringUtils.hasText(patch.getPriority())) t.setPriority(patch.getPriority());
        if (patch.getIsFree() != null) t.setIsFree(patch.getIsFree());
        if (patch.getContractId() != null) t.setContractId(patch.getContractId());
        if (patch.getRemark() != null) t.setRemark(patch.getRemark());
        if (patch.getExpectedArriveAt() != null) t.setExpectedArriveAt(patch.getExpectedArriveAt());
        t.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(t);
    }

    @Transactional
    public void dispatch(Long id, Long engineerId) {
        ServiceTask t = getRawById(id);
        if (!"NEW".equals(t.getStatus())) throw BizException.of(400, "仅新建任务可派工");
        t.setPrimaryEngineerId(engineerId);
        t.setStatus("DISPATCHED");
        mapper.updateById(t);
    }

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.ofEntries(
            Map.entry("DISPATCHED", Set.of("EN_ROUTE", "ONSITE", "CANCELLED")),
            Map.entry("EN_ROUTE", Set.of("ONSITE")),
            Map.entry("ONSITE", Set.of("DIAGNOSED")),
            Map.entry("DIAGNOSED", Set.of("REPAIRING", "QUOTING", "CANCELLED")),
            Map.entry("QUOTING", Set.of("REPAIRING", "CLOSED")),
            Map.entry("REPAIRING", Set.of("DONE", "ONSITE", "CANCELLED")),
            Map.entry("DONE", Set.of("VERIFIED")),
            Map.entry("VERIFIED", Set.of("CLOSED"))
    );

    @Transactional
    public void transition(Long id, String toStatus) {
        ServiceTask t = getRawById(id);
        assertEngineerCanAccess(t);

        // Engineer can only transition to field-relevant statuses
        if (AuthContext.isEngineerOnly()) {
            Set<String> engineerAllowed = Set.of("EN_ROUTE", "ONSITE", "DIAGNOSED", "REPAIRING", "DONE");
            if (!engineerAllowed.contains(toStatus)) {
                throw BizException.of(403, "工程师无权执行此状态变更");
            }
        }

        Set<String> targets = ALLOWED_TRANSITIONS.getOrDefault(t.getStatus(), Set.of());
        if (!targets.contains(toStatus)) {
            throw BizException.of(400, "不允许从 " + t.getStatus() + " 转到 " + toStatus);
        }

        t.setStatus(toStatus);
        LocalDateTime now = LocalDateTime.now();
        if ("ONSITE".equals(toStatus)) t.setArrivedAt(now);
        if ("DONE".equals(toStatus)) t.setFinishedAt(now);
        if ("CLOSED".equals(toStatus)) t.setClosedAt(now);
        t.setUpdatedAt(now);
        mapper.updateById(t);
        if ("DONE".equals(toStatus) || "VERIFIED".equals(toStatus)) {
            markSourcePlanDone(t);
        }
    }

    @Transactional
    public void cancel(Long taskId, String reason) {
        ServiceTask task = getRawById(taskId);
        if (Set.of("CLOSED", "CANCELLED").contains(task.getStatus())) {
            throw BizException.of(400, "该状态不可取消");
        }
        task.setStatus("CANCELLED");
        task.setCancelledAt(LocalDateTime.now());
        task.setCancelledReason(reason);
        task.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(task);
        markSourcePlanCancelled(task, reason);
    }

    private static final Map<String, String> CHECKIN_TRANSITIONS = Map.of(
            "DEPART", "EN_ROUTE",
            "ARRIVE", "ONSITE"
    );

    @Transactional
    public void checkin(Long taskId, String eventType, BigDecimal lng, BigDecimal lat,
                        BigDecimal accuracyMeters, String photoUrl, String note) {
        ServiceTask t = getRawById(taskId);
        assertEngineerCanAccess(t);

        Long engineerId = currentEngineerIdIfEngineerOnly();
        if (engineerId == null) {
            // BOSS/STAFF testing: use primary engineer or fallback
            engineerId = t.getPrimaryEngineerId() != null ? t.getPrimaryEngineerId() : 1L;
        }

        // Write timesheet entry
        TaskTimesheet ts = new TaskTimesheet();
        ts.setTaskId(taskId);
        ts.setEngineerId(engineerId);
        ts.setEventType(eventType);
        ts.setEventTime(LocalDateTime.now());
        ts.setLng(lng);
        ts.setLat(lat);
        ts.setAccuracyMeters(accuracyMeters);
        ts.setPhotoUrl(photoUrl);
        ts.setSource("APP");
        ts.setNote(note);
        timesheetMapper.insert(ts);

        // Auto-transition task status
        String targetStatus = CHECKIN_TRANSITIONS.get(eventType);
        if (targetStatus != null) {
            Set<String> targets = ALLOWED_TRANSITIONS.getOrDefault(t.getStatus(), Set.of());
            if (targets.contains(targetStatus)) {
                t.setStatus(targetStatus);
                LocalDateTime now = LocalDateTime.now();
                if ("ONSITE".equals(targetStatus)) t.setArrivedAt(now);
                t.setUpdatedAt(now);
                mapper.updateById(t);
            }
        }
    }

    private List<TaskListVO> toVOList(List<ServiceTask> tasks) {
        if (tasks.isEmpty()) return List.of();

        Map<Long, Customer> cm = batchCustomers(tasks.stream().map(ServiceTask::getCustomerId).filter(Objects::nonNull).distinct().toList());
        Map<Long, Instrument> im = batchInstruments(tasks.stream().map(ServiceTask::getInstrumentId).filter(Objects::nonNull).distinct().toList());
        Map<Long, Contract> ctm = batchContracts(tasks.stream().map(ServiceTask::getContractId).filter(Objects::nonNull).distinct().toList());
        Map<Long, Engineer> em = batchEngineers(tasks.stream().map(ServiceTask::getPrimaryEngineerId).filter(Objects::nonNull).distinct().toList());

        return tasks.stream().map(t -> toVO(t, cm, im, ctm, em)).toList();
    }

    private Map<Long, Customer> batchCustomers(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return customerMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(Customer::getId, c -> c, (a, b) -> a));
    }
    private Map<Long, Instrument> batchInstruments(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return instrumentMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(Instrument::getId, i -> i, (a, b) -> a));
    }
    private Map<Long, Contract> batchContracts(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return contractMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(Contract::getId, c -> c, (a, b) -> a));
    }
    private Map<Long, Engineer> batchEngineers(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return engineerMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(Engineer::getId, e -> e, (a, b) -> a));
    }

    private TaskListVO toVO(ServiceTask t,
                            Map<Long, Customer> customerMap,
                            Map<Long, Instrument> instrumentMap,
                            Map<Long, Contract> contractMap,
                            Map<Long, Engineer> engineerMap) {
        TaskListVO vo = new TaskListVO();
        vo.setId(t.getId());
        vo.setTaskNo(t.getTaskNo());
        vo.setTaskType(t.getTaskType());
        vo.setSource(t.getSource());
        vo.setPriority(t.getPriority());
        vo.setStatus(t.getStatus());
        vo.setFaultDesc(t.getFaultDesc());
        vo.setIsFree(t.getIsFree());
        vo.setCustomerId(t.getCustomerId());
        vo.setInstrumentId(t.getInstrumentId());
        vo.setContractId(t.getContractId());
        vo.setPrimaryEngineerId(t.getPrimaryEngineerId());
        vo.setSlaArriveDeadline(t.getSlaArriveDeadline());
        vo.setExpectedArriveAt(t.getExpectedArriveAt());
        vo.setCreatedAt(t.getCreatedAt());
        vo.setTotalCost(t.getTotalCost());

        Customer c = t.getCustomerId() != null ? customerMap.get(t.getCustomerId()) : null;
        if (c != null) vo.setCustomerName(c.getShortName() != null ? c.getShortName() : c.getName());
        Instrument i = t.getInstrumentId() != null ? instrumentMap.get(t.getInstrumentId()) : null;
        if (i != null) vo.setInstrumentLabel(i.getBrand() + " " + i.getModel());
        Contract ct = t.getContractId() != null ? contractMap.get(t.getContractId()) : null;
        if (ct != null) vo.setContractNo(ct.getContractNo());
        Engineer e = t.getPrimaryEngineerId() != null ? engineerMap.get(t.getPrimaryEngineerId()) : null;
        if (e != null) vo.setPrimaryEngineerName(e.getRealName());
        return vo;
    }

    private String generateTaskNo() {
        String prefix = "T-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMM"));
        return prefix + "-" + String.format("%03d", SEQ.getAndIncrement());
    }

    private void markSourcePlanDone(ServiceTask task) {
        Long planId = parsePlanId(task);
        if (planId != null) servicePlanService.markDone(planId, task.getId());
    }

    private void markSourcePlanCancelled(ServiceTask task, String reason) {
        Long planId = parsePlanId(task);
        if (planId != null) servicePlanService.markCancelled(planId, task.getId(), reason);
    }

    private Long parsePlanId(ServiceTask task) {
        if (task == null || !"PLAN".equals(task.getSource()) || !StringUtils.hasText(task.getSourceRef())) {
            return null;
        }
        try {
            return Long.valueOf(task.getSourceRef());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
