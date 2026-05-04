package com.rms.admin.controller;

import com.rms.admin.service.EmployeeService;
import com.rms.admin.service.EmployeeService.CreateRequest;
import com.rms.admin.service.EmployeeService.EmployeeStats;
import com.rms.admin.service.EmployeeService.EmployeeVO;
import com.rms.admin.service.EmployeeService.ResetPasswordRequest;
import com.rms.admin.service.EmployeeService.RoleVO;
import com.rms.admin.service.EmployeeService.UpdateRequest;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.PageResult;
import com.rms.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/employees")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS})
public class EmployeeController {

    private final EmployeeService service;

    @GetMapping("/roles")
    public R<List<RoleVO>> listRoles() {
        return R.ok(service.listInternalRoles());
    }

    @GetMapping("/stats")
    public R<EmployeeStats> stats() {
        return R.ok(service.stats());
    }

    @GetMapping
    public R<PageResult<EmployeeVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(service.page(keyword, role, status, page, size));
    }

    @GetMapping("/{id}")
    public R<EmployeeVO> detail(@PathVariable Long id) {
        return R.ok(service.detail(id));
    }

    @PostMapping
    public R<Long> create(@RequestBody CreateRequest req) {
        return R.ok(service.create(req));
    }

    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @RequestBody UpdateRequest req) {
        service.update(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/reset-password")
    public R<Void> resetPassword(@PathVariable Long id, @RequestBody ResetPasswordRequest req) {
        service.resetPassword(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/toggle-status")
    public R<Void> toggleStatus(@PathVariable Long id) {
        service.toggleStatus(id);
        return R.ok();
    }
}
