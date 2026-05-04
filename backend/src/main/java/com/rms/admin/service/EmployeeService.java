package com.rms.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rms.auth.AuthContext;
import com.rms.auth.Roles;
import com.rms.auth.entity.SysUser;
import com.rms.auth.mapper.SysUserMapper;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class EmployeeService {

    private final SysUserMapper userMapper;
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder encoder;

    private static final Set<String> INTERNAL_ROLES = Set.of(Roles.BOSS, Roles.STAFF, Roles.ENGINEER);

    public static record EmployeeVO(
            Long id, String username, String realName, String phone, String email,
            Integer status, String roleCode, String roleName,
            LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public static record RoleVO(Long id, String code, String name) {}

    public List<RoleVO> listInternalRoles() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, code, name FROM sys_role WHERE code IN ('BOSS','STAFF','ENGINEER') ORDER BY id");
        List<RoleVO> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            out.add(new RoleVO(((Number) r.get("id")).longValue(),
                    (String) r.get("code"), (String) r.get("name")));
        }
        return out;
    }

    public PageResult<EmployeeVO> page(String keyword, String role, Integer status,
                                       int page, int size) {
        if (page < 1) page = 1;
        if (size < 1 || size > 200) size = 20;

        List<Long> internalIds;
        if (StringUtils.hasText(role)) {
            if (!INTERNAL_ROLES.contains(role))
                throw BizException.of(400, "角色必须是 BOSS / STAFF / ENGINEER");
            internalIds = jdbc.queryForList(
                    "SELECT DISTINCT ur.user_id FROM sys_user_role ur " +
                            "JOIN sys_role r ON r.id = ur.role_id WHERE r.code = ?",
                    Long.class, role);
        } else {
            internalIds = jdbc.queryForList(
                    "SELECT DISTINCT ur.user_id FROM sys_user_role ur " +
                            "JOIN sys_role r ON r.id = ur.role_id " +
                            "WHERE r.code IN ('BOSS','STAFF','ENGINEER')",
                    Long.class);
        }
        if (internalIds.isEmpty()) return new PageResult<>(0, List.of());

        LambdaQueryWrapper<SysUser> qw = new LambdaQueryWrapper<>();
        qw.in(SysUser::getId, internalIds);
        if (StringUtils.hasText(keyword)) {
            String k = keyword.trim();
            qw.and(w -> w.like(SysUser::getUsername, k)
                    .or().like(SysUser::getRealName, k)
                    .or().like(SysUser::getPhone, k)
                    .or().like(SysUser::getEmail, k));
        }
        if (status != null) qw.eq(SysUser::getStatus, status);
        qw.orderByDesc(SysUser::getId);

        IPage<SysUser> p = userMapper.selectPage(new Page<>(page, size), qw);
        Map<Long, String[]> rolesByUser = loadInternalRolesForUsers(
                p.getRecords().stream().map(SysUser::getId).toList());
        List<EmployeeVO> list = new ArrayList<>();
        for (SysUser u : p.getRecords()) {
            String[] r = rolesByUser.getOrDefault(u.getId(), new String[]{null, null});
            list.add(new EmployeeVO(u.getId(), u.getUsername(), u.getRealName(), u.getPhone(),
                    u.getEmail(), u.getStatus(), r[0], r[1], u.getCreatedAt(), u.getUpdatedAt()));
        }
        return new PageResult<>(p.getTotal(), list);
    }

    public EmployeeVO detail(Long id) {
        SysUser u = userMapper.selectById(id);
        if (u == null) throw BizException.of(404, "员工不存在");
        String[] r = loadInternalRolesForUsers(List.of(id))
                .getOrDefault(id, new String[]{null, null});
        return new EmployeeVO(u.getId(), u.getUsername(), u.getRealName(), u.getPhone(),
                u.getEmail(), u.getStatus(), r[0], r[1], u.getCreatedAt(), u.getUpdatedAt());
    }

    /** 批量查用户的内部角色(BOSS/STAFF/ENGINEER 之一)。返回 Map&lt;userId, [code, name]&gt;。 */
    private Map<Long, String[]> loadInternalRolesForUsers(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(userIds.size(), "?"));
        String sql = "SELECT ur.user_id, r.code, r.name FROM sys_user_role ur " +
                "JOIN sys_role r ON r.id = ur.role_id " +
                "WHERE ur.user_id IN (" + placeholders + ") " +
                "AND r.code IN ('BOSS','STAFF','ENGINEER')";
        List<Map<String, Object>> rows = jdbc.queryForList(sql, userIds.toArray());
        Map<Long, String[]> out = new HashMap<>();
        for (Map<String, Object> r : rows) {
            Long uid = ((Number) r.get("user_id")).longValue();
            // If a user has multiple internal roles, keep the first encountered.
            out.putIfAbsent(uid, new String[]{(String) r.get("code"), (String) r.get("name")});
        }
        return out;
    }

    public static record EmployeeStats(long total, long active, long disabled,
                                       long boss, long staff, long engineer) {}

    /** 一次查完前端所有 KPI，替代原先 6 次请求。 */
    public EmployeeStats stats() {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT " +
                        "  COUNT(DISTINCT u.id) AS total, " +
                        "  COUNT(DISTINCT CASE WHEN u.status = 1 THEN u.id END) AS active, " +
                        "  COUNT(DISTINCT CASE WHEN u.status = 0 THEN u.id END) AS disabled, " +
                        "  COUNT(DISTINCT CASE WHEN r.code = 'BOSS'     THEN u.id END) AS boss, " +
                        "  COUNT(DISTINCT CASE WHEN r.code = 'STAFF'    THEN u.id END) AS staff, " +
                        "  COUNT(DISTINCT CASE WHEN r.code = 'ENGINEER' THEN u.id END) AS engineer " +
                        "FROM sys_user u " +
                        "JOIN sys_user_role ur ON ur.user_id = u.id " +
                        "JOIN sys_role r ON r.id = ur.role_id " +
                        "WHERE r.code IN ('BOSS','STAFF','ENGINEER')");
        return new EmployeeStats(
                asLong(row.get("total")), asLong(row.get("active")), asLong(row.get("disabled")),
                asLong(row.get("boss")), asLong(row.get("staff")), asLong(row.get("engineer")));
    }

    private static long asLong(Object v) { return v == null ? 0 : ((Number) v).longValue(); }

    public static record CreateRequest(String username, String password,
                                       String realName, String phone, String email, String roleCode) {}

    @Transactional
    public Long create(CreateRequest req) {
        if (!StringUtils.hasText(req.username)) throw BizException.of(400, "用户名不能为空");
        if (!StringUtils.hasText(req.password) || req.password.length() < 6)
            throw BizException.of(400, "初始密码至少 6 位");
        if (!INTERNAL_ROLES.contains(req.roleCode))
            throw BizException.of(400, "角色必须是 BOSS / STAFF / ENGINEER");
        if (!StringUtils.hasText(req.realName)) throw BizException.of(400, "姓名不能为空");

        SysUser exist = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.username.trim()).last("LIMIT 1"));
        if (exist != null) throw BizException.of(400, "用户名已存在");

        SysUser u = new SysUser();
        u.setUsername(req.username.trim());
        u.setPasswordHash(encoder.encode(req.password));
        u.setRealName(req.realName.trim());
        u.setPhone(req.phone);
        u.setEmail(req.email);
        u.setStatus(1);
        userMapper.insert(u);

        Long roleId = resolveRoleId(req.roleCode);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", u.getId(), roleId);

        return u.getId();
    }

    public static record UpdateRequest(String realName, String phone, String email, String roleCode) {}

    @Transactional
    public void update(Long id, UpdateRequest req) {
        SysUser u = userMapper.selectById(id);
        if (u == null) throw BizException.of(404, "员工不存在");
        if (StringUtils.hasText(req.realName)) u.setRealName(req.realName.trim());
        if (req.phone != null) u.setPhone(req.phone);
        if (req.email != null) u.setEmail(req.email);
        userMapper.updateById(u);

        if (StringUtils.hasText(req.roleCode)) {
            if (!INTERNAL_ROLES.contains(req.roleCode))
                throw BizException.of(400, "角色必须是 BOSS / STAFF / ENGINEER");
            Long currentRoleId = currentInternalRoleId(id);
            Long newRoleId = resolveRoleId(req.roleCode);
            if (!Objects.equals(currentRoleId, newRoleId)) {
                // Protect: cannot demote the last active BOSS.
                if (isDemotingLastBoss(id, req.roleCode)) {
                    throw BizException.of(400, "系统至少保留一名在职老板，无法改变其角色");
                }
                // Remove old internal-role assignments, add new one.
                jdbc.update("DELETE FROM sys_user_role WHERE user_id = ? " +
                        "AND role_id IN (SELECT id FROM sys_role WHERE code IN ('BOSS','STAFF','ENGINEER'))", id);
                jdbc.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", id, newRoleId);
            }
        }
    }

    public static record ResetPasswordRequest(String newPassword) {}

    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest req) {
        if (req == null || !StringUtils.hasText(req.newPassword) || req.newPassword.length() < 6)
            throw BizException.of(400, "新密码至少 6 位");
        SysUser u = userMapper.selectById(id);
        if (u == null) throw BizException.of(404, "员工不存在");
        u.setPasswordHash(encoder.encode(req.newPassword));
        userMapper.updateById(u);
    }

    @Transactional
    public void toggleStatus(Long id) {
        SysUser u = userMapper.selectById(id);
        if (u == null) throw BizException.of(404, "员工不存在");
        Long me = AuthContext.current() != null ? AuthContext.current().id() : null;
        if (Objects.equals(me, id))
            throw BizException.of(400, "不能停用自己的账号");

        int currentStatus = u.getStatus() == null ? 1 : u.getStatus();
        int newStatus = currentStatus == 1 ? 0 : 1;
        if (newStatus == 0 && isLastActiveBoss(id)) {
            throw BizException.of(400, "系统至少保留一名在职老板，无法停用");
        }
        u.setStatus(newStatus);
        userMapper.updateById(u);
    }

    private Long resolveRoleId(String code) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM sys_role WHERE code = ?", Long.class, code);
        if (ids.isEmpty()) throw BizException.of(500, "角色字典缺失: " + code);
        return ids.get(0);
    }

    private Long currentInternalRoleId(Long userId) {
        List<Long> ids = jdbc.queryForList(
                "SELECT r.id FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id " +
                        "WHERE ur.user_id = ? AND r.code IN ('BOSS','STAFF','ENGINEER') LIMIT 1",
                Long.class, userId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private boolean isLastActiveBoss(Long userId) {
        Long bossCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user u " +
                        "JOIN sys_user_role ur ON ur.user_id = u.id " +
                        "JOIN sys_role r ON r.id = ur.role_id " +
                        "WHERE r.code = 'BOSS' AND u.status = 1 AND u.id != ?",
                Long.class, userId);
        // If this user IS an active boss and nobody else is, they are the last one.
        List<Integer> self = jdbc.queryForList(
                "SELECT 1 FROM sys_user u JOIN sys_user_role ur ON ur.user_id = u.id " +
                        "JOIN sys_role r ON r.id = ur.role_id " +
                        "WHERE r.code = 'BOSS' AND u.status = 1 AND u.id = ?",
                Integer.class, userId);
        return !self.isEmpty() && (bossCount == null || bossCount == 0);
    }

    private boolean isDemotingLastBoss(Long userId, String newRoleCode) {
        if (Roles.BOSS.equals(newRoleCode)) return false;
        return isLastActiveBoss(userId);
    }
}
