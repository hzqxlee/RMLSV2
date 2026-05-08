package com.rms.task.controller;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.task.entity.TaskQuotation;
import com.rms.task.service.QuotationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class QuotationController {

    private final QuotationService service;

    @GetMapping("/tasks/{taskId}/quotation")
    public R<TaskQuotation> getByTaskId(@PathVariable Long taskId) {
        return R.ok(service.getByTaskId(taskId));
    }

    @PostMapping("/tasks/{taskId}/quotation")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> create(@PathVariable Long taskId, @RequestBody TaskQuotation q) {
        return R.ok(service.create(taskId, q));
    }

    @PostMapping("/quotations/{id}/send")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> send(@PathVariable Long id) {
        service.send(id);
        return R.ok();
    }

    @PostMapping("/quotations/{id}/customer-approve")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> customerApprove(@PathVariable Long id, @RequestBody Map<String, String> body) {
        service.customerApprove(id, body.getOrDefault("confirmedBy", "customer"));
        return R.ok();
    }

    @PostMapping("/quotations/{id}/reject")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> reject(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? "" : body.getOrDefault("reason", "");
        service.reject(id, reason);
        return R.ok();
    }
}
