package com.rms.cost.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.cost.entity.*;
import com.rms.cost.mapper.CostSummaryMapper;
import com.rms.cost.mapper.ExpenseMapper;
import com.rms.cost.mapper.PartsUsageMapper;
import com.rms.cost.mapper.TimesheetMapper;
import com.rms.cost.service.TaskCostService;
import com.rms.common.BizException;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import com.rms.task.entity.ServiceTask;
import com.rms.task.service.TaskAccessService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/cost")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class CostController {

    private final TimesheetMapper timesheetMapper;
    private final ExpenseMapper expenseMapper;
    private final PartsUsageMapper partsUsageMapper;
    private final CostSummaryMapper summaryMapper;
    private final EngineerMapper engineerMapper;
    private final TaskAccessService taskAccessService;
    private final TaskCostService taskCostService;

    @Data public static class TaskCostView {
        private TaskCostSummary summary;
        private List<TaskTimesheet> timesheet;
        private List<TaskExpense> expenses;
        private List<TaskPartsUsage> partsUsage;
    }

    @GetMapping("/task/{taskId}")
    public R<TaskCostView> taskCost(@PathVariable Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        TaskCostView v = new TaskCostView();
        v.setSummary(summaryMapper.selectById(taskId));
        v.setTimesheet(timesheetMapper.selectList(new LambdaQueryWrapper<TaskTimesheet>().eq(TaskTimesheet::getTaskId, taskId).orderByAsc(TaskTimesheet::getEventTime)));
        v.setExpenses(expenseMapper.selectList(new LambdaQueryWrapper<TaskExpense>().eq(TaskExpense::getTaskId, taskId)));
        v.setPartsUsage(partsUsageMapper.selectList(new LambdaQueryWrapper<TaskPartsUsage>().eq(TaskPartsUsage::getTaskId, taskId)));
        return R.ok(v);
    }

    @Transactional
    @PostMapping("/task/{taskId}/timesheet")
    public R<Long> addTimesheet(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        taskAccessService.requireCanAccess(taskId);
        TaskTimesheet t = new TaskTimesheet();
        t.setTaskId(taskId);
        Long currentEngineerId = taskAccessService.currentEngineerIdIfEngineerOnly();
        t.setEngineerId(currentEngineerId != null ? currentEngineerId : Long.valueOf(body.getOrDefault("engineerId", 1).toString()));
        t.setEventType((String) body.get("eventType"));
        t.setEventTime(LocalDateTime.now());
        t.setSource((String) body.getOrDefault("source", "MANUAL"));
        t.setNote((String) body.get("note"));
        timesheetMapper.insert(t);
        taskCostService.recompute(taskId);
        return R.ok(t.getId());
    }

    /** 费用列表（支持 engineerId 过滤，手机端"我的报销"用）。 */
    @GetMapping("/expense")
    public R<List<TaskExpense>> listExpenses(
            @RequestParam(required = false) Long engineerId,
            @RequestParam(required = false) String approvalStatus) {
        LambdaQueryWrapper<TaskExpense> qw = new LambdaQueryWrapper<>();
        Long currentEngineerId = taskAccessService.currentEngineerIdIfEngineerOnly();
        if (currentEngineerId != null) engineerId = currentEngineerId;
        if (engineerId != null) qw.eq(TaskExpense::getEngineerId, engineerId);
        if (approvalStatus != null && !approvalStatus.isBlank()) qw.eq(TaskExpense::getApprovalStatus, approvalStatus);
        qw.orderByDesc(TaskExpense::getId);
        return R.ok(expenseMapper.selectList(qw));
    }

    /** 所有待审批差旅/费用，老板用。 */
    @GetMapping("/expense/pending")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<List<TaskExpense>> pendingExpenses() {
        return R.ok(expenseMapper.selectList(
                new LambdaQueryWrapper<TaskExpense>()
                        .eq(TaskExpense::getApprovalStatus, "PENDING")
                        .orderByDesc(TaskExpense::getId)));
    }

    @PostMapping("/expense/{id}/approve")
    @RequireRole({Roles.BOSS})
    public R<Void> approveExpense(@PathVariable Long id) {
        TaskExpense e = expenseMapper.selectById(id);
        if (e == null) throw BizException.of(404, "费用记录不存在");
        // Atomic check-and-set to prevent two approvers from racing on the same row.
        TaskExpense patch = new TaskExpense();
        patch.setApprovalStatus("APPROVED");
        int changed = expenseMapper.update(patch, new LambdaQueryWrapper<TaskExpense>()
                .eq(TaskExpense::getId, id)
                .eq(TaskExpense::getApprovalStatus, "PENDING"));
        if (changed == 0) throw BizException.of(400, "当前状态不可审批（可能已被其他人处理）");
        taskCostService.recompute(e.getTaskId());
        return R.ok();
    }

    @PostMapping("/expense/{id}/reject")
    @RequireRole({Roles.BOSS})
    public R<Void> rejectExpense(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        TaskExpense e = expenseMapper.selectById(id);
        if (e == null) throw BizException.of(404, "费用记录不存在");
        TaskExpense patch = new TaskExpense();
        patch.setApprovalStatus("REJECTED");
        if (body != null && body.get("reason") != null) {
            patch.setRemark((e.getRemark() == null ? "" : e.getRemark() + " | ") + "[驳回] " + body.get("reason"));
        }
        int changed = expenseMapper.update(patch, new LambdaQueryWrapper<TaskExpense>()
                .eq(TaskExpense::getId, id)
                .eq(TaskExpense::getApprovalStatus, "PENDING"));
        if (changed == 0) throw BizException.of(400, "当前状态不可驳回（可能已被其他人处理）");
        taskCostService.recompute(e.getTaskId());
        return R.ok();
    }

    @Transactional
    @PostMapping("/task/{taskId}/expense")
    public R<Long> addExpense(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        ServiceTask task = taskAccessService.requireCanAccess(taskId);
        TaskExpense e = new TaskExpense();
        e.setTaskId(taskId);
        Long currentEngineerId = taskAccessService.currentEngineerIdForCurrentUser();
        if (AuthContext.isEngineerOnly() && currentEngineerId == null) {
            throw BizException.of(403, "No engineer profile bound to current user");
        }
        Long engineerId = currentEngineerId != null
                ? currentEngineerId
                : Long.valueOf(body.getOrDefault("engineerId", task.getPrimaryEngineerId() == null ? 1 : task.getPrimaryEngineerId()).toString());
        Engineer engineer = engineerMapper.selectById(engineerId);
        e.setEngineerId(engineerId);
        e.setEngineerName(engineer != null && engineer.getRealName() != null
                ? engineer.getRealName()
                : (String) body.getOrDefault("engineerName", "Engineer"));
        e.setExpenseType((String) body.getOrDefault("expenseType", "OTHER"));
        e.setAmount(new BigDecimal(body.getOrDefault("amount", "0").toString()));
        e.setOccurredOn(java.time.LocalDate.now());
        e.setApprovalStatus(e.getAmount().compareTo(BigDecimal.valueOf(50)) <= 0 ? "APPROVED" : "PENDING");
        e.setRemark((String) body.get("remark"));
        expenseMapper.insert(e);
        taskCostService.recompute(taskId);
        return R.ok(e.getId());
    }

    /**
     * 任务领用配件：从库存扣减 + 写 inventory_flow(OUT) + 写 task_parts_usage + 重算成本。
     * 一步到位，避免前端还要调多个接口。
     */
    @Transactional
    @PostMapping("/task/{taskId}/parts-usage")
    public R<Long> addPartsUsage(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        taskAccessService.requireCanAccess(taskId);
        Long partsId = Long.valueOf(body.get("partsId").toString());
        BigDecimal qty = new BigDecimal(body.get("qty").toString());
        String costOwner = (String) body.getOrDefault("costOwner", "CONTRACT");
        String remark = (String) body.get("remark");
        var me = com.rms.auth.AuthContext.current();
        String operatorName = me != null ? me.realName() : null;
        return R.ok(taskCostService.addPartsUsage(taskId, partsId, qty, costOwner, remark, operatorName));
    }

    @Transactional
    @PostMapping("/task/{taskId}/recompute")
    public R<TaskCostSummary> manualRecompute(@PathVariable Long taskId) {
        taskAccessService.requireCanAccess(taskId);
        return R.ok(taskCostService.recompute(taskId));
    }
}
