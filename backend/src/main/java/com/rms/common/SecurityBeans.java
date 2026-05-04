package com.rms.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Shared singletons for password hashing. BCryptPasswordEncoder is thread-safe
 * and has non-trivial initialization — two-plus instances per application made
 * auditors complain.
 */
@Configuration
public class SecurityBeans {

    @Bean
    public BCryptPasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
