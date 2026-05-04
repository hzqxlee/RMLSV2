package com.rms.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.UserPrincipal;
import com.rms.auth.entity.SysUser;
import com.rms.auth.mapper.SysUserMapper;
import com.rms.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final JwtService jwtService;
    private final BCryptPasswordEncoder encoder;

    public record LoginResult(String token, UserPrincipal user) {}

    public LoginResult login(String username, String password) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password))
            throw BizException.of(400, "用户名或密码不能为空");

        SysUser u = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        if (u == null || !encoder.matches(password, u.getPasswordHash()))
            throw BizException.of(401, "用户名或密码错误");
        if (u.getStatus() != null && u.getStatus() == 0)
            throw BizException.of(403, "账号已停用");

        List<String> roles = userMapper.selectRoleCodes(u.getId());
        UserPrincipal p = new UserPrincipal(u.getId(), u.getUsername(), u.getRealName(), roles);
        return new LoginResult(jwtService.sign(p), p);
    }

    public UserPrincipal me(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw BizException.of(404, "用户不存在");
        List<String> roles = userMapper.selectRoleCodes(u.getId());
        return new UserPrincipal(u.getId(), u.getUsername(), u.getRealName(), roles);
    }

    public void changePassword(Long userId, String oldPassword, String newPassword) {
        if (!StringUtils.hasText(newPassword) || newPassword.length() < 6)
            throw BizException.of(400, "新密码至少 6 位");
        if (newPassword.equals(oldPassword))
            throw BizException.of(400, "新密码不能与旧密码相同");

        SysUser u = userMapper.selectById(userId);
        if (u == null) throw BizException.of(404, "用户不存在");
        if (!StringUtils.hasText(oldPassword) || !encoder.matches(oldPassword, u.getPasswordHash()))
            throw BizException.of(400, "旧密码错误");

        u.setPasswordHash(encoder.encode(newPassword));
        userMapper.updateById(u);
    }
}
