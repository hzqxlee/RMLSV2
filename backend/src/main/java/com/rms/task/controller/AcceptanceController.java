package com.rms.task.controller;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.task.entity.TaskAcceptance;
import com.rms.task.service.AcceptanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/tasks/{taskId}/acceptance")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class AcceptanceController {

    private final AcceptanceService service;

    @GetMapping
    public R<TaskAcceptance> getByTaskId(@PathVariable Long taskId) {
        return R.ok(service.getByTaskId(taskId));
    }

    @PostMapping
    public R<Long> create(@PathVariable Long taskId, @RequestBody TaskAcceptance acceptance) {
        return R.ok(service.create(taskId, acceptance));
    }
}
