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
import com.rms.task.dto.TaskListVO;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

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

    private static final AtomicLong SEQ = new AtomicLong(100);

    public PageResult<TaskListVO> page(String status, String type, String keyword, Long customerId, Long engineerId, int page, int size) {
        LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(ServiceTask::getStatus, status);
        if (StringUtils.hasText(type)) qw.eq(ServiceTask::getTaskType, type);
        if (customerId != null) qw.eq(ServiceTask::getCustomerId, customerId);
        if (engineerId != null) qw.eq(ServiceTask::getPrimaryEngineerId, engineerId);
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(ServiceTask::getTaskNo, keyword).or().like(ServiceTask::getFaultDesc, keyword));
        }
        applyEngineerFilter(qw);
        qw.orderByDesc(ServiceTask::getId);

        Page<ServiceTask> p = new Page<>(page, size);
        Page<ServiceTask> result = mapper.selectPage(p, qw);

        List<TaskListVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(result.getTotal(), list);
    }

    public Map<String, List<TaskListVO>> kanban() {
        List<String> statuses = List.of("NEW", "DISPATCHED", "ONSITE", "DIAGNOSED", "REPAIRING", "DONE", "VERIFIED", "CLOSED");
        Map<String, List<TaskListVO>> map = new LinkedHashMap<>();
        for (String s : statuses) {
            LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
            qw.eq(ServiceTask::getStatus, s);
            applyEngineerFilter(qw);
            qw.orderByDesc(ServiceTask::getId).last("LIMIT 50");
            map.put(s, mapper.selectList(qw).stream().map(this::toVO).collect(Collectors.toList()));
        }
        return map;
    }

    public TaskListVO getDetail(Long id) {
        ServiceTask t = mapper.selectById(id);
        if (t == null) throw BizException.of(404, "任务不存在");
        assertEngineerCanAccess(t);
        return toVO(t);
    }

    /** ENGINEER 仅看到 primary_engineer_id 绑自己的任务；BOSS/STAFF 无限制。 */
    private void applyEngineerFilter(LambdaQueryWrapper<ServiceTask> qw) {
        Long myEngineerId = currentEngineerIdIfEngineerOnly();
        if (myEngineerId != null) qw.eq(ServiceTask::getPrimaryEngineerId, myEngineerId);
    }

    private void assertEngineerCanAccess(ServiceTask t) {
        Long myEngineerId = currentEngineerIdIfEngineerOnly();
        if (myEngineerId != null && !myEngineerId.equals(t.getPrimaryEngineerId())) {
            throw BizException.of(403, "无权访问该任务");
        }
    }

    /** 返回当前 ENGINEER-only 用户对应的 engineer.id；其他角色（或登录未开）返回 null 表不过滤。 */
    private Long currentEngineerIdIfEngineerOnly() {
        if (!AuthContext.isEngineerOnly()) return null;
        var me = AuthContext.current();
        if (me == null) return null;
        LambdaQueryWrapper<Engineer> eq = new LambdaQueryWrapper<>();
        eq.eq(Engineer::getUserId, me.id()).last("LIMIT 1");
        Engineer e = engineerMapper.selectOne(eq);
        return e == null ? -1L : e.getId();  // -1 = 没绑工程师，查不出任何任务（安全默认）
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

    @Transactional
    public void transition(Long id, String toStatus) {
        ServiceTask t = getRawById(id);
        assertEngineerCanAccess(t);
        Set<String> allowedForward = Map.of(
                "DISPATCHED", "ONSITE",
                "ONSITE", "DIAGNOSED",
                "DIAGNOSED", "REPAIRING",
                "REPAIRING", "DONE",
                "DONE", "VERIFIED",
                "VERIFIED", "CLOSED"
        ).entrySet().stream().filter(e -> e.getKey().equals(t.getStatus()) && e.getValue().equals(toStatus))
                .map(Map.Entry::getValue).collect(Collectors.toSet());
        if (!allowedForward.contains(toStatus)) {
            throw BizException.of(400, "不允许从 " + t.getStatus() + " 转到 " + toStatus);
        }
        t.setStatus(toStatus);
        LocalDateTime now = LocalDateTime.now();
        if ("ONSITE".equals(toStatus)) t.setArrivedAt(now);
        if ("DONE".equals(toStatus)) t.setFinishedAt(now);
        if ("CLOSED".equals(toStatus)) t.setClosedAt(now);
        mapper.updateById(t);
    }

    private TaskListVO toVO(ServiceTask t) {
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

        if (t.getCustomerId() != null) {
            Customer c = customerMapper.selectById(t.getCustomerId());
            if (c != null) vo.setCustomerName(c.getShortName() != null ? c.getShortName() : c.getName());
        }
        if (t.getInstrumentId() != null) {
            Instrument i = instrumentMapper.selectById(t.getInstrumentId());
            if (i != null) vo.setInstrumentLabel(i.getBrand() + " " + i.getModel());
        }
        if (t.getContractId() != null) {
            Contract c = contractMapper.selectById(t.getContractId());
            if (c != null) vo.setContractNo(c.getContractNo());
        }
        if (t.getPrimaryEngineerId() != null) {
            Engineer e = engineerMapper.selectById(t.getPrimaryEngineerId());
            if (e != null) vo.setPrimaryEngineerName(e.getRealName());
        }
        return vo;
    }

    private String generateTaskNo() {
        String prefix = "T-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMM"));
        return prefix + "-" + String.format("%03d", SEQ.getAndIncrement());
    }
}
