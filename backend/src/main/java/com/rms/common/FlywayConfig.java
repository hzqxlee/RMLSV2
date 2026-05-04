package com.rms.common;

import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Flyway 启动策略:先 repair(刷新 checksum),再 migrate。
 *
 * <p>我们在开发期会编辑已经 applied 的迁移(例如改 SQL 语法从 H2-only 的 DATEADD 换成
 * 跨库的 TIMESTAMPADD),导致 Flyway 校验失败拒绝启动。repair-then-migrate 的组合
 * 让本地/测试环境自动接受这种编辑;生产环境如果严格禁止改历史迁移,可以把这个 Bean
 * 关掉(去掉 @Configuration 或加 @Profile 限制)。
 */
@Configuration
public class FlywayConfig {

    @Bean
    public FlywayMigrationStrategy repairOnStartup() {
        return flyway -> {
            flyway.repair();
            flyway.migrate();
        };
    }
}
