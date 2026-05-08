package com.rms.admin.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.admin.entity.AuditLog;
import com.rms.admin.entity.DictItem;
import com.rms.admin.entity.Notification;
import com.rms.admin.entity.SysParam;
import com.rms.admin.mapper.AuditMapper;
import com.rms.admin.mapper.DictMapper;
import com.rms.admin.mapper.NotificationMapper;
import com.rms.admin.mapper.SysParamMapper;
import com.rms.auth.AuthContext;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class AdminController {

    private final DictMapper dictMapper;
    private final SysParamMapper paramMapper;
    private final AuditMapper auditMapper;
    private final NotificationMapper notificationMapper;

    @GetMapping("/dict")
    public R<List<DictItem>> dictByType(@RequestParam(required = false) String typeCode) {
        LambdaQueryWrapper<DictItem> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(typeCode)) qw.eq(DictItem::getTypeCode, typeCode);
        qw.eq(DictItem::getStatus, 1).orderByAsc(DictItem::getTypeCode).orderByAsc(DictItem::getSortNo);
        return R.ok(dictMapper.selectList(qw));
    }

    @GetMapping("/params")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<List<SysParam>> params() {
        // 硬上限 1000 防止异常放大。sys_param 业务上应在几十条内。
        return R.ok(paramMapper.selectList(
                new LambdaQueryWrapper<SysParam>().orderByAsc(SysParam::getParamKey).last("LIMIT 1000")));
    }

    @PostMapping("/params/{key}")
    @RequireRole({Roles.BOSS})
    public R<Void> updateParam(@PathVariable String key, @RequestBody java.util.Map<String, String> body) {
        SysParam p = paramMapper.selectOne(new LambdaQueryWrapper<SysParam>().eq(SysParam::getParamKey, key));
        if (p != null) {
            p.setParamValue(body.get("value"));
            paramMapper.updateById(p);
        }
        return R.ok();
    }

    @GetMapping("/audit")
    @RequireRole({Roles.BOSS})
    public R<PageResult<AuditLog>> audit(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "30") int size) {
        LambdaQueryWrapper<AuditLog> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(action)) qw.eq(AuditLog::getAction, action);
        if (StringUtils.hasText(targetType)) qw.eq(AuditLog::getTargetType, targetType);
        qw.orderByDesc(AuditLog::getId);
        Page<AuditLog> p = auditMapper.selectPage(new Page<>(page, size), qw);
        return R.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @GetMapping("/notifications")
    public R<List<Notification>> notifications(@RequestParam(required = false) Long userId) {
        var me = AuthContext.current();
        if (me == null) throw BizException.of(401, "Not logged in");
        if (!AuthContext.hasRole(Roles.BOSS) && !AuthContext.hasRole(Roles.STAFF)) {
            userId = me.id();
        } else if (userId == null) {
            userId = me.id();
        }
        LambdaQueryWrapper<Notification> qw = new LambdaQueryWrapper<>();
        qw.eq(Notification::getUserId, userId).orderByDesc(Notification::getId).last("LIMIT 30");
        return R.ok(notificationMapper.selectList(qw));
    }

    @PostMapping("/notifications/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        Notification n = notificationMapper.selectById(id);
        if (n != null) {
            var me = AuthContext.current();
            if (me == null) throw BizException.of(401, "Not logged in");
            if (!AuthContext.hasRole(Roles.BOSS) && !AuthContext.hasRole(Roles.STAFF)
                    && !me.id().equals(n.getUserId())) {
                throw BizException.of(403, "No permission to modify this notification");
            }
            n.setIsRead(1);
            n.setReadAt(java.time.LocalDateTime.now());
            notificationMapper.updateById(n);
        }
        return R.ok();
    }
}
