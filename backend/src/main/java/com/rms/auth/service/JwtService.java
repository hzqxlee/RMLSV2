package com.rms.auth.service;

import com.rms.auth.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

@Service
public class JwtService {

    @Value("${app.auth.jwt-secret:rms-v2-default-dev-secret-please-override-via-env-variable-in-prod}") private String secret;
    @Value("${app.auth.jwt-ttl-hours:24}") private long ttlHours;

    private SecretKey key;

    @PostConstruct
    void init() {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            // HS256 需要至少 256 位；短 secret 自动 pad 到 32 字节
            byte[] padded = new byte[32];
            System.arraycopy(bytes, 0, padded, 0, Math.min(bytes.length, 32));
            bytes = padded;
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    public String sign(UserPrincipal u) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + ttlHours * 3600 * 1000);
        return Jwts.builder()
                .subject(String.valueOf(u.id()))
                .claim("username", u.username())
                .claim("realName", u.realName())
                .claim("roles", u.roles())
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();
    }

    public UserPrincipal parse(String token) {
        try {
            Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Long id = Long.parseLong(c.getSubject());
            @SuppressWarnings("unchecked")
            List<String> roles = c.get("roles", List.class);
            return new UserPrincipal(id, c.get("username", String.class), c.get("realName", String.class),
                    roles == null ? List.of() : roles);
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }
}
