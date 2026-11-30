package com.tmc.attendance.kiosk;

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

/**
 * RBAC và audit tại kiosk. Quét QR là API công khai của màn hình kiosk; chỉ thao tác đối soát của bảo vệ
 * (ADR-10) cần token. Token cũng được dùng để kiosk tự xác thực với identity-service (vai trò KIOSK).
 */
@Configuration
public class KioskSecurityConfig {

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
        return new JdbcAuditWriter(jdbc, "audit_log");
    }

    @Bean
    RbacInterceptor rbacInterceptor(HmacAccessTokenService tokens, RbacPolicy policy, IAuditWriter audit, Clock clock) {
        return new RbacInterceptor(tokens, policy, audit, clock);
    }

    @Configuration
    static class Web implements org.springframework.web.servlet.config.annotation.WebMvcConfigurer {

        private final RbacInterceptor interceptor;

        Web(RbacInterceptor interceptor) {
            this.interceptor = interceptor;
        }

        @Override
        public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
            registry.addInterceptor(interceptor).addPathPatterns("/api/**");
        }
    }
}
