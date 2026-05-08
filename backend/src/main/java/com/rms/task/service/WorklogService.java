package com.rms.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.task.entity.TaskWorklog;
import com.rms.task.mapper.TaskWorklogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WorklogService {

    private final TaskWorklogMapper mapper;
    private final TaskAccessService taskAccessService;

    public List<TaskWorklog> list(Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        return mapper.selectList(
                new LambdaQueryWrapper<TaskWorklog>()
                        .eq(TaskWorklog::getTaskId, taskId)
                        .orderByDesc(TaskWorklog::getCreatedAt));
    }

    public Long create(Long taskId, String logType, String content, String fileUrl,
                       BigDecimal lng, BigDecimal lat, Long createdBy) {
        taskAccessService.requireCanAccess(taskId);
        TaskWorklog w = new TaskWorklog();
        w.setTaskId(taskId);
        w.setLogType(logType);
        w.setContent(content);
        w.setFileUrl(fileUrl);
        w.setLng(lng);
        w.setLat(lat);
        w.setCreatedBy(createdBy);
        w.setCreatedAt(LocalDateTime.now());
        mapper.insert(w);
        return w.getId();
    }
}
