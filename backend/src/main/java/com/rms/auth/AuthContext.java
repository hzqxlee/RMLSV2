package com.rms.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 在 service 层读当前用户：null = 未登录或 auth.enabled=false。 */
public final class AuthContext {
    private AuthContext() {}

    public static UserPrincipal current() {
        try {
            var attrs = RequestContextHolder.getRequestAttributes();
            if (!(attrs instanceof ServletRequestAttributes sa)) return null;
            HttpServletRequest req = sa.getRequest();
            Object v = req.getAttribute(UserPrincipal.REQUEST_ATTR);
            return v instanceof UserPrincipal p ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean hasRole(String role) {
        UserPrincipal p = current();
        return p != null && p.roles() != null && p.roles().contains(role);
    }

    public static boolean isEngineerOnly() {
        UserPrincipal p = current();
        if (p == null || p.roles() == null) return false;
        return p.roles().contains(Roles.ENGINEER)
            && !p.roles().contains(Roles.BOSS)
            && !p.roles().contains(Roles.STAFF);
    }
}
