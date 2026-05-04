package com.rms.external;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.customer.entity.Customer;
import com.rms.external.mapper.EnterpriseCacheMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/** 企业工商信息缓存读写——controller 与 service 共用。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnterpriseCacheStore {

    private final EnterpriseCacheMapper cacheMapper;

    /** 模糊建议：用 keyword 或 name 做 LIKE 匹配，过滤负缓存。 */
    public List<EnterpriseCache> suggest(String keyword, int limit) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) return Collections.emptyList();
        int safeLimit = Math.min(Math.max(limit, 1), 20);

        LambdaQueryWrapper<EnterpriseCache> qw = new LambdaQueryWrapper<>();
        qw.isNotNull(EnterpriseCache::getName)
          .and(w -> w.like(EnterpriseCache::getKeyword, kw).or().like(EnterpriseCache::getName, kw))
          .orderByDesc(EnterpriseCache::getHitCount)
          .orderByDesc(EnterpriseCache::getUpdatedAt)
          .last("LIMIT " + safeLimit);
        return cacheMapper.selectList(qw);
    }

    /** 客户保存后回写缓存。已有实数据不覆盖；负缓存/无则提升为 MANUAL 源。 */
    public void upsertFromCustomer(Customer c) {
        if (c == null || !StringUtils.hasText(c.getName())) return;
        String kw = c.getName().trim();

        LambdaQueryWrapper<EnterpriseCache> qw = new LambdaQueryWrapper<>();
        qw.eq(EnterpriseCache::getKeyword, kw).last("LIMIT 1");
        EnterpriseCache existing = cacheMapper.selectOne(qw);
        LocalDateTime now = LocalDateTime.now();

        if (existing == null) {
            EnterpriseCache cache = new EnterpriseCache();
            cache.setKeyword(kw);
            cache.setName(c.getName());
            cache.setCreditCode(c.getCreditCode());
            cache.setRegLocation(c.getAddress());
            cache.setDistrictCode(c.getRegion());
            cache.setCity(c.getRegionName());
            cache.setSource("MANUAL");
            cache.setHitCount(0);
            cache.setCreatedAt(now);
            cache.setUpdatedAt(now);
            try { cacheMapper.insert(cache); }
            catch (Exception e) { log.debug("cache manual insert skipped: {}", e.getMessage()); }
        } else if (!StringUtils.hasText(existing.getName())) {
            // 负缓存 → 升级为实数据
            existing.setName(c.getName());
            existing.setCreditCode(c.getCreditCode());
            existing.setRegLocation(c.getAddress());
            existing.setDistrictCode(c.getRegion());
            existing.setCity(c.getRegionName());
            existing.setSource("MANUAL");
            existing.setUpdatedAt(now);
            cacheMapper.updateById(existing);
        }
        // 已有实数据 → 不覆盖（外部权威 API 优先）
    }
}
