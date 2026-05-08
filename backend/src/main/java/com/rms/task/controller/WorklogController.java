package com.rms.task.controller;

import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.task.entity.TaskWorklog;
import com.rms.task.service.WorklogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/tasks/{taskId}/worklogs")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class WorklogController {

    private final WorklogService service;

    @GetMapping
    public R<List<TaskWorklog>> list(@PathVariable Long taskId) {
        return R.ok(service.list(taskId));
    }

    @PostMapping
    public R<Long> create(@PathVariable Long taskId, @RequestBody Map<String, Object> body) {
        String logType = (String) body.get("logType");
        String content = (String) body.get("content");
        String fileUrl = (String) body.get("fileUrl");
        BigDecimal lng = body.get("lng") != null ? new BigDecimal(body.get("lng").toString()) : null;
        BigDecimal lat = body.get("lat") != null ? new BigDecimal(body.get("lat").toString()) : null;
        var me = AuthContext.current();
        Long createdBy = me != null ? me.id() : null;
        return R.ok(service.create(taskId, logType, content, fileUrl, lng, lat, createdBy));
    }
}
