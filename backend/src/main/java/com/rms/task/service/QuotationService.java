package com.rms.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.common.BizException;
import com.rms.task.entity.TaskQuotation;
import com.rms.task.mapper.TaskQuotationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
public class QuotationService {

    private final TaskQuotationMapper mapper;
    private final TaskAccessService taskAccessService;
    private static final AtomicLong SEQ = new AtomicLong(100);

    public TaskQuotation getByTaskId(Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        return mapper.selectOne(
                new LambdaQueryWrapper<TaskQuotation>()
                        .eq(TaskQuotation::getTaskId, taskId)
                        .orderByDesc(TaskQuotation::getId)
                        .last("LIMIT 1"));
    }

    @Transactional
    public Long create(Long taskId, TaskQuotation q) {
        taskAccessService.requireCanAccess(taskId);
        // Prevent duplicate draft
        TaskQuotation existing = getByTaskId(taskId);
        if (existing != null && "DRAFT".equals(existing.getStatus())) {
            throw BizException.of(400, "已有草稿报价，请先处理");
        }
        q.setId(null);
        q.setTaskId(taskId);
        q.setQuoteNo("Q-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMM")) + "-" + String.format("%03d", SEQ.getAndIncrement()));
        if (q.getStatus() == null) q.setStatus("DRAFT");
        if (q.getValidDays() == null) q.setValidDays(7);
        q.setCreatedAt(LocalDateTime.now());
        mapper.insert(q);
        return q.getId();
    }

    @Transactional
    public void send(Long id) {
        TaskQuotation q = mapper.selectById(id);
        if (q == null) throw BizException.of(404, "报价不存在");
        if (!"DRAFT".equals(q.getStatus())) throw BizException.of(400, "仅草稿可发送");
        q.setStatus("SENT");
        q.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(q);
    }

    @Transactional
    public void customerApprove(Long id, String confirmedBy) {
        TaskQuotation q = mapper.selectById(id);
        if (q == null) throw BizException.of(404, "报价不存在");
        if (!"SENT".equals(q.getStatus())) throw BizException.of(400, "仅已发送报价可确认");
        q.setStatus("CUSTOMER_APPROVED");
        q.setCustomerConfirmedBy(confirmedBy);
        q.setCustomerConfirmedAt(LocalDateTime.now());
        q.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(q);
    }

    @Transactional
    public void reject(Long id, String reason) {
        TaskQuotation q = mapper.selectById(id);
        if (q == null) throw BizException.of(404, "报价不存在");
        if (!"SENT".equals(q.getStatus())) throw BizException.of(400, "仅已发送报价可驳回");
        q.setStatus("REJECTED");
        q.setRemark(reason);
        q.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(q);
    }
}
