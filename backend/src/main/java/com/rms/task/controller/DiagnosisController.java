package com.rms.task.controller;

import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.task.entity.TaskDiagnosis;
import com.rms.task.service.DiagnosisService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/tasks/{taskId}/diagnosis")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class DiagnosisController {

    private final DiagnosisService service;

    @GetMapping
    public R<TaskDiagnosis> getByTaskId(@PathVariable Long taskId) {
        return R.ok(service.getByTaskId(taskId));
    }

    @PostMapping
    public R<Long> createOrUpdate(@PathVariable Long taskId, @RequestBody TaskDiagnosis diagnosis) {
        var me = AuthContext.current();
        if (me != null) diagnosis.setDiagnosedBy(me.id());
        return R.ok(service.createOrUpdate(taskId, diagnosis));
    }
}
