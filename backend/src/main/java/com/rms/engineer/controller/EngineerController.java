package com.rms.engineer.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/engineers")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class EngineerController {
    private final EngineerMapper mapper;

    @GetMapping
    public R<List<Engineer>> list(@RequestParam(required = false) String status) {
        LambdaQueryWrapper<Engineer> qw = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) qw.eq(Engineer::getStatus, status);
        qw.orderByAsc(Engineer::getId);
        return R.ok(mapper.selectList(qw));
    }
}
