package com.rms.plan.controller;

import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.plan.service.ServicePlanService;
import com.rms.task.service.TaskAccessService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/service-plans")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ServicePlanController {

    private final ServicePlanService service;
    private final TaskAccessService taskAccessService;

    @Data
    public static class PlanVO {
        private Long id;
        private Long contractId;
        private String contractNo;
        private Long customerId;
        private String customerName;
        private Long instrumentId;
        private String instrumentLabel;
        private String planType;
        private LocalDate plannedDate;
        private String status;
        private Long scheduledEngineerId;
        private String scheduledEngineerName;
        private Long taskId;
        private String taskNo;
        private LocalDate executionWindowStart;
        private LocalDate executionWindowEnd;
    }

    @GetMapping
    public R<PageResult<PlanVO>> list(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long engineerId,
            @RequestParam(required = false) Long contractId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        // 工程师只能看自己 engineer.id 绑定的计划，不能用 sys_user.id 过滤。
        if (AuthContext.isEngineerOnly()) {
            engineerId = taskAccessService.currentEngineerIdIfEngineerOnly();
        }
        return R.ok(service.list(from, to, status, engineerId, contractId, page, size));
    }

    @GetMapping("/my-upcoming")
    public R<List<PlanVO>> myUpcoming(@RequestParam(defaultValue = "30") int days) {
        var me = AuthContext.current();
        if (me == null) return R.ok(List.of());
        if (AuthContext.isEngineerOnly()) {
            Long engineerId = taskAccessService.currentEngineerIdIfEngineerOnly();
            if (engineerId == null) return R.ok(List.of());
            return R.ok(service.getUpcomingByEngineer(engineerId, days));
        }
        return R.ok(service.list(LocalDate.now(), LocalDate.now().plusDays(days),
                "PENDING,SCHEDULED", null, null, 1, 200).getList());
    }

    @PostMapping("/{id}/assign")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> assignEngineer(@PathVariable Long id, @RequestBody Map<String, Long> body) {
        service.assignEngineer(id, body.get("engineerId"));
        return R.ok();
    }

    @PostMapping("/{id}/generate-task")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Map<String, Long>> generateTask(@PathVariable Long id) {
        Long taskId = service.generateTask(id);
        return R.ok(Map.of("taskId", taskId));
    }

    @PostMapping("/batch-generate-tasks")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Map<String, List<Long>>> batchGenerateTasks(@RequestBody Map<String, List<Long>> body) {
        List<Long> taskIds = service.batchGenerateTasks(body.get("ids"));
        return R.ok(Map.of("taskIds", taskIds));
    }

    @PostMapping("/{id}/skip")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> skip(@PathVariable Long id, @RequestBody Map<String, String> body) {
        service.skipPlan(id, body.get("reason"));
        return R.ok();
    }

    @PutMapping("/{id}/reschedule")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> reschedule(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        LocalDate newDate = LocalDate.parse(body.get("plannedDate").toString());
        service.reschedulePlan(id, newDate);
        return R.ok();
    }
}
