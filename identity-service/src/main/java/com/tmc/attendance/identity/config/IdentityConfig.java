package com.tmc.attendance.identity.config;

import com.tmc.attendance.audit.JdbcAuditWriter;
import com.tmc.attendance.audit.rbac.HmacAccessTokenService;
import com.tmc.attendance.audit.rbac.RbacInterceptor;
import com.tmc.attendance.audit.rbac.RbacPolicy;
import com.tmc.attendance.contracts.IAuditWriter;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Nối các cài đặt cụ thể vào interface (composition root). Lớp nghiệp vụ chỉ thấy interface (DIP). */
@Configuration
public class IdentityConfig implements WebMvcConfigurer {

    private final RbacInterceptor rbacInterceptor;

    public IdentityConfig(RbacInterceptor rbacInterceptor) {
        this.rbacInterceptor = rbacInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rbacInterceptor).addPathPatterns("/api/**");
    }

    @Configuration
    static class Beans {

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        HmacAccessTokenService accessTokenService(@Value("${tmc.auth.secret}") String secret) {
            return new HmacAccessTokenService(secret);
        }

        @Bean
        RbacPolicy rbacPolicy() {
            return RbacPolicy.defaultPolicy();
        }

        @Bean
        IAuditWriter auditWriter(JdbcTemplate jdbc) {
            return new JdbcAuditWriter(jdbc, "identity.audit_log");
        }

        @Bean
        RbacInterceptor rbacInterceptor(HmacAccessTokenService tokens, RbacPolicy policy, IAuditWriter audit,
                                        Clock clock) {
            return new RbacInterceptor(tokens, policy, audit, clock);
        }
    }
}
