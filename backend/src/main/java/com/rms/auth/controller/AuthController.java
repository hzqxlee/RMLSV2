package com.rms.auth.controller;

import com.rms.auth.UserPrincipal;
import com.rms.auth.service.AuthService;
import com.rms.common.BizException;
import com.rms.common.R;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Data
    public static class LoginBody {
        private String username;
        private String password;
    }

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody LoginBody body) {
        AuthService.LoginResult r = authService.login(body.getUsername(), body.getPassword());
        return R.ok(Map.of("token", r.token(), "user", r.user()));
    }

    @GetMapping("/me")
    public R<UserPrincipal> me(HttpServletRequest req) {
        UserPrincipal p = (UserPrincipal) req.getAttribute(UserPrincipal.REQUEST_ATTR);
        if (p == null) throw BizException.of(401, "未登录");
        return R.ok(authService.me(p.id()));
    }

    /** JWT 无状态登出：后端不持久化黑名单，仅告知前端清 token 即可。 */
    @PostMapping("/logout")
    public R<Void> logout() {
        return R.ok();
    }

    @Data
    public static class ChangePasswordBody {
        private String oldPassword;
        private String newPassword;
    }

    /** 当前登录用户修改自己的密码。要求提供旧密码校验。 */
    @PostMapping("/change-password")
    public R<Void> changePassword(@RequestBody ChangePasswordBody body, HttpServletRequest req) {
        UserPrincipal p = (UserPrincipal) req.getAttribute(UserPrincipal.REQUEST_ATTR);
        if (p == null) throw BizException.of(401, "未登录");
        authService.changePassword(p.id(), body.getOldPassword(), body.getNewPassword());
        return R.ok();
    }
}
