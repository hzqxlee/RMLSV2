package com.rms.external;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.R;
import com.rms.external.mapper.EnterpriseCacheMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 企业工商信息查询代理（天眼查）。
 * Token 存后端 env，不下发前端。
 * 命中缓存 → DB 直出；未命中 → 调 API + 回写缓存（含 miss 负缓存）。
 * 本 token 实际可用端点：/services/open/ic/baseinfo/normal（精确查询）。
 */
@Slf4j
@RestController
@RequestMapping("/external/enterprise")
@RequireRole({Roles.BOSS, Roles.STAFF})
public class EnterpriseController {

    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final String token;
    private final EnterpriseCacheMapper cacheMapper;
    private final EnterpriseCacheStore cacheStore;

    public EnterpriseController(
            @Value("${tianyancha.base-url:https://open.api.tianyancha.com}") String baseUrl,
            @Value("${tianyancha.token:}") String token,
            EnterpriseCacheMapper cacheMapper,
            EnterpriseCacheStore cacheStore) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.token = token;
        this.cacheMapper = cacheMapper;
        this.cacheStore = cacheStore;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        this.restTemplate = new RestTemplate(factory);
    }

    @Data
    public static class EnterpriseBrief {
        private String name;
        private String creditCode;
        private String legalPerson;
        private String regStatus;
        private String regLocation;
        private String regCapital;
        private String estiblishTime;
        private String city;
        private String district;
        private String districtCode;
        private String businessScope;
        private String industry;
        private String source;       // TIANYANCHA / CACHE
        private Boolean fromCache;
    }

    /** 按客户名精确查询。先查本地缓存，miss 才调外部 API。 */
    @GetMapping("/search")
    public R<EnterpriseBrief> search(@RequestParam String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) return R.ok(null);

        // 1) 查缓存
        LambdaQueryWrapper<EnterpriseCache> qw = new LambdaQueryWrapper<>();
        qw.eq(EnterpriseCache::getKeyword, kw).last("LIMIT 1");
        EnterpriseCache cached = cacheMapper.selectOne(qw);
        if (cached != null) {
            cached.setHitCount((cached.getHitCount() == null ? 0 : cached.getHitCount()) + 1);
            cached.setUpdatedAt(LocalDateTime.now());
            cacheMapper.updateById(cached);
            // 负缓存：name/creditCode 同时为空 → 之前查过但没结果
            if (!StringUtils.hasText(cached.getName()) && !StringUtils.hasText(cached.getCreditCode())) {
                return R.ok(null);
            }
            return R.ok(fromCache(cached));
        }

        // 2) 调外部 API
        if (!StringUtils.hasText(token)) throw BizException.of(500, "TIANYANCHA_TOKEN 未配置");
        Map<String, Object> body = callTianyancha(kw);

        Object errorCodeObj = body == null ? null : body.get("error_code");
        String errorCode = errorCodeObj == null ? "" : errorCodeObj.toString();
        String reason = body == null ? "" : String.valueOf(body.get("reason"));

        if ("300000".equals(errorCode) || body == null) {
            // 经查无结果 → 负缓存
            writeCache(kw, null);
            return R.ok(null);
        }
        if (!"0".equals(errorCode)) {
            log.warn("tianyancha error_code={} reason={}", errorCode, reason);
            throw BizException.of(502, "天眼查: " + reason);
        }

        Object result = body.get("result");
        if (!(result instanceof Map<?, ?> r)) {
            writeCache(kw, null);
            return R.ok(null);
        }

        EnterpriseBrief brief = mapItem(r);
        writeCache(kw, brief);
        brief.setFromCache(false);
        brief.setSource("TIANYANCHA");
        return R.ok(brief);
    }

    /** 按关键字从本地缓存模糊搜索（不调外部 API）。用于输入建议。 */
    @GetMapping("/suggest")
    public R<java.util.List<EnterpriseBrief>> suggest(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "10") int limit) {
        java.util.List<EnterpriseBrief> out = new java.util.ArrayList<>();
        for (EnterpriseCache c : cacheStore.suggest(keyword, limit)) {
            EnterpriseBrief b = new EnterpriseBrief();
            b.setName(c.getName());
            b.setCreditCode(c.getCreditCode());
            b.setLegalPerson(c.getLegalPerson());
            b.setRegStatus(c.getRegStatus());
            b.setRegLocation(c.getRegLocation());
            b.setCity(c.getCity());
            b.setDistrict(c.getDistrict());
            b.setDistrictCode(c.getDistrictCode());
            b.setIndustry(c.getIndustry());
            b.setSource(c.getSource());
            b.setFromCache(true);
            out.add(b);
        }
        return R.ok(out);
    }

    /** 清除单条缓存（通过 keyword），便于强制刷新。 */
    @DeleteMapping("/cache")
    public R<Integer> clearCache(@RequestParam String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) return R.ok(0);
        LambdaQueryWrapper<EnterpriseCache> qw = new LambdaQueryWrapper<>();
        qw.eq(EnterpriseCache::getKeyword, kw);
        return R.ok(cacheMapper.delete(qw));
    }

    // ── private ───────────────────────────────────────────

    private Map<String, Object> callTianyancha(String keyword) {
        String url = baseUrl + "/services/open/ic/baseinfo/normal";
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", token);
        HttpEntity<Void> req = new HttpEntity<>(headers);
        try {
            // 使用 UriComponentsBuilder 正确处理中文编码
            org.springframework.web.util.UriComponentsBuilder builder =
                    org.springframework.web.util.UriComponentsBuilder.fromHttpUrl(url)
                            .queryParam("keyword", keyword);
            java.net.URI uri = builder.build().encode().toUri();
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restTemplate.exchange(uri, HttpMethod.GET, req, Map.class).getBody();
            return resp;
        } catch (Exception e) {
            log.warn("tianyancha call failed: {}", e.getMessage());
            throw BizException.of(502, "外部查询失败: " + e.getMessage());
        }
    }

    private EnterpriseBrief mapItem(Map<?, ?> m) {
        EnterpriseBrief b = new EnterpriseBrief();
        b.setName(str(m.get("name")));
        b.setCreditCode(str(m.get("creditCode")));
        b.setLegalPerson(str(m.get("legalPersonName")));
        b.setRegStatus(str(m.get("regStatus")));
        b.setRegLocation(str(m.get("regLocation")));
        b.setRegCapital(str(m.get("regCapital")));
        b.setEstiblishTime(str(m.get("estiblishTime")));
        b.setCity(str(m.get("city")));
        b.setDistrict(str(m.get("district")));
        b.setDistrictCode(str(m.get("districtCode")));
        b.setBusinessScope(str(m.get("businessScope")));
        b.setIndustry(str(m.get("industry")));
        return b;
    }

    private EnterpriseBrief fromCache(EnterpriseCache c) {
        EnterpriseBrief b = new EnterpriseBrief();
        b.setName(c.getName());
        b.setCreditCode(c.getCreditCode());
        b.setLegalPerson(c.getLegalPerson());
        b.setRegStatus(c.getRegStatus());
        b.setRegLocation(c.getRegLocation());
        b.setRegCapital(c.getRegCapital());
        b.setEstiblishTime(c.getEstiblishTime());
        b.setCity(c.getCity());
        b.setDistrict(c.getDistrict());
        b.setDistrictCode(c.getDistrictCode());
        b.setBusinessScope(c.getBusinessScope());
        b.setIndustry(c.getIndustry());
        b.setSource("CACHE");
        b.setFromCache(true);
        return b;
    }

    private void writeCache(String keyword, EnterpriseBrief brief) {
        EnterpriseCache c = new EnterpriseCache();
        c.setKeyword(keyword);
        c.setSource("TIANYANCHA");
        c.setHitCount(1);
        LocalDateTime now = LocalDateTime.now();
        c.setCreatedAt(now);
        c.setUpdatedAt(now);
        if (brief != null) {
            c.setName(brief.getName());
            c.setCreditCode(brief.getCreditCode());
            c.setLegalPerson(brief.getLegalPerson());
            c.setRegStatus(brief.getRegStatus());
            c.setRegLocation(brief.getRegLocation());
            c.setRegCapital(brief.getRegCapital());
            c.setEstiblishTime(brief.getEstiblishTime());
            c.setCity(brief.getCity());
            c.setDistrict(brief.getDistrict());
            c.setDistrictCode(brief.getDistrictCode());
            c.setBusinessScope(brief.getBusinessScope());
            c.setIndustry(brief.getIndustry());
        }
        try {
            cacheMapper.insert(c);
        } catch (Exception e) {
            // 并发/重复键 → 忽略（下次读会命中）
            log.debug("cache insert skipped: {}", e.getMessage());
        }
    }

    private String str(Object v) { return v == null ? null : v.toString(); }
}
