package com.rms.auth.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rms.auth.UserPrincipal;
import com.rms.auth.service.JwtService;
import com.rms.common.R;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 检 Authorization: Bearer <token>，合法则把 UserPrincipal 放入 request attribute；
 * 不合法 / 缺失 → 对非白名单路径返回 401 JSON。
 */
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final ObjectMapper mapper = new ObjectMapper();
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Value("${app.auth.enabled:true}") private boolean enabled;

    /** 白名单（相对 context-path /api 之下的 URI）。登录、H2 控制台、心跳等放行。 */
    private static final List<String> PUBLIC_PATHS = List.of(
            "/auth/login",
            "/h2-console/**"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (!enabled) { chain.doFilter(req, res); return; }

        String path = req.getServletPath();  // 已剥离 context-path /api
        if (isPublic(path)) { chain.doFilter(req, res); return; }

        String auth = req.getHeader("Authorization");
        if (!StringUtils.hasText(auth) || !auth.startsWith("Bearer ")) {
            writeUnauthorized(res, "请先登录");
            return;
        }
        String token = auth.substring(7).trim();
        UserPrincipal p = jwtService.parse(token);
        if (p == null) {
            writeUnauthorized(res, "登录已过期，请重新登录");
            return;
        }
        req.setAttribute(UserPrincipal.REQUEST_ATTR, p);
        chain.doFilter(req, res);
    }

    private boolean isPublic(String path) {
        for (String pattern : PUBLIC_PATHS) {
            if (pathMatcher.match(pattern, path)) return true;
        }
        return false;
    }

    private void writeUnauthorized(HttpServletResponse res, String msg) throws IOException {
        res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        res.setContentType("application/json;charset=utf-8");
        mapper.writeValue(res.getWriter(), R.fail(401, msg));
    }
}
