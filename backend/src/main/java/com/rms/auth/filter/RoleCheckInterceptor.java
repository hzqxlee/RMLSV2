package com.rms.auth.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rms.auth.RequireRole;
import com.rms.auth.UserPrincipal;
import com.rms.common.R;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.List;

/**
 * 端点级 RBAC 拦截。
 * - 未标注 @RequireRole → 只要求登录（JwtFilter 已处理，这里放行）
 * - @RequireRole(空数组) → 同上
 * - @RequireRole({BOSS,STAFF}) → 任一匹配即通过
 * - app.auth.enabled=false → 整体 bypass（测试场景）
 */
@Component
public class RoleCheckInterceptor implements HandlerInterceptor {

    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${app.auth.enabled:true}") private boolean enabled;

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (!enabled) return true;
        if (!(handler instanceof HandlerMethod hm)) return true;

        RequireRole m = hm.getMethodAnnotation(RequireRole.class);
        RequireRole c = hm.getBeanType().getAnnotation(RequireRole.class);
        RequireRole eff = m != null ? m : c;
        if (eff == null || eff.value().length == 0) return true;  // only auth required

        UserPrincipal p = (UserPrincipal) req.getAttribute(UserPrincipal.REQUEST_ATTR);
        if (p == null || p.roles() == null) { write403(res, "未登录"); return false; }

        List<String> required = Arrays.asList(eff.value());
        for (String r : p.roles()) if (required.contains(r)) return true;

        write403(res, "没有权限：需要角色 " + String.join("/", required));
        return false;
    }

    private void write403(HttpServletResponse res, String msg) throws Exception {
        res.setStatus(HttpServletResponse.SC_FORBIDDEN);
        res.setContentType("application/json;charset=utf-8");
        mapper.writeValue(res.getWriter(), R.fail(403, msg));
    }
}
