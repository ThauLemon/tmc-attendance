package com.tmc.attendance.service;

import com.tmc.attendance.audit.JdbcAuditWriter;
import com.tmc.attendance.audit.rbac.HmacAccessTokenService;
import com.tmc.attendance.audit.rbac.ITokenVerifier;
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

/** RBAC và audit cho API tra cứu. Service này chỉ kiểm token, không cấp token (chỉ cần ITokenVerifier). */
@Configuration
public class AttendanceSecurityConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ITokenVerifier tokenVerifier(@Value("${tmc.auth.secret}") String secret) {
        return new HmacAccessTokenService(secret);
    }

    @Bean
    IAuditWriter auditWriter(JdbcTemplate jdbc) {
        return new JdbcAuditWriter(jdbc, "attendance.audit_log");
    }

    @Bean
    RbacInterceptor rbacInterceptor(ITokenVerifier verifier, IAuditWriter audit, Clock clock) {
        return new RbacInterceptor(verifier, RbacPolicy.defaultPolicy(), audit, clock);
    }

    @Configuration
    static class Web implements WebMvcConfigurer {

        private final RbacInterceptor interceptor;

        Web(RbacInterceptor interceptor) {
            this.interceptor = interceptor;
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(interceptor).addPathPatterns("/api/**");
        }
    }
}
