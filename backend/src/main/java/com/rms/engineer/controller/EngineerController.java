package com.rms.engineer.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.R;
import com.rms.engineer.entity.Engineer;
import com.rms.engineer.mapper.EngineerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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

    @PostMapping("/me/location")
    public R<Void> updateMyLocation(@RequestBody Map<String, Object> body) {
        var me = AuthContext.current();
        if (me == null) throw BizException.of(401, "未登录");

        LambdaQueryWrapper<Engineer> qw = new LambdaQueryWrapper<>();
        qw.eq(Engineer::getUserId, me.id()).last("LIMIT 1");
        Engineer eng = mapper.selectOne(qw);
        if (eng == null) throw BizException.of(404, "工程师档案不存在");

        BigDecimal lng = body.get("lng") != null ? new BigDecimal(body.get("lng").toString()) : null;
        BigDecimal lat = body.get("lat") != null ? new BigDecimal(body.get("lat").toString()) : null;
        if (lng == null || lat == null) throw BizException.of(400, "经纬度不能为空");

        eng.setCurrentLng(lng);
        eng.setCurrentLat(lat);
        eng.setLastLocationTime(LocalDateTime.now());
        mapper.updateById(eng);
        return R.ok();
    }
}
