package com.rms.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.task.entity.TaskDiagnosis;
import com.rms.task.mapper.TaskDiagnosisMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class DiagnosisService {

    private final TaskDiagnosisMapper mapper;
    private final TaskAccessService taskAccessService;

    public TaskDiagnosis getByTaskId(Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        return mapper.selectOne(
                new LambdaQueryWrapper<TaskDiagnosis>()
                        .eq(TaskDiagnosis::getTaskId, taskId)
                        .last("LIMIT 1"));
    }

    @Transactional
    public Long createOrUpdate(Long taskId, TaskDiagnosis diagnosis) {
        taskAccessService.requireCanAccess(taskId);
        TaskDiagnosis existing = getByTaskId(taskId);
        if (existing != null) {
            // Update existing
            if (diagnosis.getSymptom() != null) existing.setSymptom(diagnosis.getSymptom());
            if (diagnosis.getAiSuggestion() != null) existing.setAiSuggestion(diagnosis.getAiSuggestion());
            if (diagnosis.getAiUsed() != null) existing.setAiUsed(diagnosis.getAiUsed());
            if (diagnosis.getFinalCause() != null) existing.setFinalCause(diagnosis.getFinalCause());
            if (diagnosis.getSolution() != null) existing.setSolution(diagnosis.getSolution());
            if (diagnosis.getRecurrenceRisk() != null) existing.setRecurrenceRisk(diagnosis.getRecurrenceRisk());
            existing.setDiagnosedAt(LocalDateTime.now());
            mapper.updateById(existing);
            return existing.getId();
        }
        diagnosis.setId(null);
        diagnosis.setTaskId(taskId);
        diagnosis.setDiagnosedAt(LocalDateTime.now());
        diagnosis.setCreatedAt(LocalDateTime.now());
        mapper.insert(diagnosis);
        return diagnosis.getId();
    }
}
