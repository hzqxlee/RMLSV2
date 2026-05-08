package com.rms.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.AuthContext;
import com.rms.common.BizException;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TaskAccessService {

    private final ServiceTaskMapper taskMapper;
    private final EngineerMapper engineerMapper;
    private final JdbcTemplate jdbc;

    public ServiceTask requireTask(Long taskId) {
        ServiceTask task = taskMapper.selectById(taskId);
        if (task == null) throw BizException.of(404, "Task not found");
        return task;
    }

    public ServiceTask requireCanAccess(Long taskId) {
        ServiceTask task = requireTask(taskId);
        assertCanAccess(task);
        return task;
    }

    public void assertCanAccess(ServiceTask task) {
        Long engineerId = currentEngineerIdIfEngineerOnly();
        if (engineerId != null && !isAssignedToEngineer(task, engineerId)) {
            throw BizException.of(403, "No permission to access this task");
        }
    }

    public Long currentEngineerIdIfEngineerOnly() {
        if (!AuthContext.isEngineerOnly()) return null;
        Long engineerId = currentEngineerIdForCurrentUser();
        return engineerId == null ? -1L : engineerId;
    }

    public Long currentEngineerIdForCurrentUser() {
        Engineer engineer = currentEngineerForCurrentUser();
        return engineer == null ? null : engineer.getId();
    }

    public Engineer currentEngineerForCurrentUser() {
        var me = AuthContext.current();
        if (me == null) return null;
        return engineerMapper.selectOne(new LambdaQueryWrapper<Engineer>()
                .eq(Engineer::getUserId, me.id())
                .last("LIMIT 1"));
    }

    public boolean isAssignedToEngineer(ServiceTask task, Long engineerId) {
        if (task == null || engineerId == null) return false;
        if (engineerId.equals(task.getPrimaryEngineerId())) return true;
        Long count = jdbc.queryForObject(
                "SELECT COUNT(1) FROM task_engineer WHERE task_id = ? AND engineer_id = ?",
                Long.class,
                task.getId(),
                engineerId);
        return count != null && count > 0;
    }
}
