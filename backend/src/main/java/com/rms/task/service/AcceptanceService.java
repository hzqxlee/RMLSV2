package com.rms.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.common.BizException;
import com.rms.task.entity.TaskAcceptance;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.TaskAcceptanceMapper;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AcceptanceService {

    private final TaskAcceptanceMapper mapper;
    private final ServiceTaskMapper taskMapper;
    private final ServiceTaskService taskService;
    private final TaskAccessService taskAccessService;

    public TaskAcceptance getByTaskId(Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        return mapper.selectOne(
                new LambdaQueryWrapper<TaskAcceptance>()
                        .eq(TaskAcceptance::getTaskId, taskId)
                        .last("LIMIT 1"));
    }

    @Transactional
    public Long create(Long taskId, TaskAcceptance acceptance) {
        taskAccessService.requireCanAccess(taskId);
        TaskAcceptance existing = getByTaskId(taskId);
        if (existing != null) throw BizException.of(400, "该任务已有验收记录");

        acceptance.setId(null);
        acceptance.setTaskId(taskId);
        acceptance.setSignedAt(LocalDateTime.now());
        acceptance.setCreatedAt(LocalDateTime.now());
        mapper.insert(acceptance);

        // Auto-transition task to VERIFIED
        ServiceTask task = taskMapper.selectById(taskId);
        if (task != null && "DONE".equals(task.getStatus())) {
            taskService.transition(taskId, "VERIFIED");
        }

        return acceptance.getId();
    }
}
