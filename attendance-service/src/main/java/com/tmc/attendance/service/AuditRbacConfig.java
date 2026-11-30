package com.tmc.attendance.service;

import com.tmc.attendance.audit.IAuditReader;
import com.tmc.attendance.audit.JdbcAuditReader;
import com.tmc.attendance.audit.JdbcAuditWriter;
import com.tmc.attendance.audit.rbac.DefaultRbacAuthorizer;
import com.tmc.attendance.audit.rbac.IRbacAuthorizer;
import com.tmc.attendance.audit.rbac.Permission;
import com.tmc.attendance.audit.rbac.RbacHandlerInterceptor;
import com.tmc.attendance.audit.rbac.RbacPolicy;
import com.tmc.attendance.audit.rbac.RbacRouteRule;
import com.tmc.attendance.contracts.IAuditWriter;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Cấu hình tích hợp {@code audit-lib} (chỉ INSERT/SELECT) và RBAC tối thiểu cho {@code attendance-service}.
 *
 * <p>Áp dụng OCP/DIP: gắn RBAC theo {@link RbacRouteRule} mà không phải sửa các controller nghiệp vụ có sẵn;
 * tự động dùng DB role đặc quyền tối thiểu ({@code audit_writer} / {@code audit_reader}) khi được cấu hình.
 */
@Configuration
public class AuditRbacConfig {

    private final List<HikariDataSource> managedAuditPools = new ArrayList<>();

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Value("${tmc.audit.writer-username:}")
    private String auditWriterUsername;

    @Value("${tmc.audit.writer-password:}")
    private String auditWriterPassword;

    @Value("${tmc.audit.reader-username:}")
    private String auditReaderUsername;

    @Value("${tmc.audit.reader-password:}")
    private String auditReaderPassword;

    @Value("${tmc.rbac.enabled:true}")
    private boolean rbacEnabled;

    @Bean
    Clock auditClock() {
        return Clock.systemUTC();
    }

    @Bean
    IAuditWriter auditWriter(JdbcTemplate primaryJdbc) {
        JdbcTemplate writerJdbc = createDedicatedJdbcOrFallback(
                primaryJdbc, "audit-writer-pool", auditWriterUsername, auditWriterPassword);
        return new JdbcAuditWriter(writerJdbc);
    }

    @Bean
    IAuditReader auditReader(JdbcTemplate primaryJdbc) {
        JdbcTemplate readerJdbc = createDedicatedJdbcOrFallback(
                primaryJdbc, "audit-reader-pool", auditReaderUsername, auditReaderPassword);
        return new JdbcAuditReader(readerJdbc);
    }

    @Bean
    RbacPolicy rbacPolicy() {
        return RbacPolicy.defaultPolicy();
    }

    @Bean
    IRbacAuthorizer rbacAuthorizer(RbacPolicy policy, IAuditWriter auditWriter, Clock auditClock) {
        return new DefaultRbacAuthorizer(policy, auditWriter, auditClock);
    }

    @Bean
    RbacHandlerInterceptor rbacHandlerInterceptor(
            IRbacAuthorizer authorizer, IAuditWriter auditWriter, Clock auditClock) {
        List<RbacRouteRule> rules = List.of(
                new RbacRouteRule("GET", "/api/audit/**", Permission.AUDIT_READ),
                new RbacRouteRule("GET", "/api/audit", Permission.AUDIT_READ),
                new RbacRouteRule("GET", "/api/attendance/flagged", Permission.ATTENDANCE_REVIEW_FLAGGED),
                new RbacRouteRule("GET", "/api/attendance/pending-verification", Permission.ATTENDANCE_REVIEW_FLAGGED),
                new RbacRouteRule("GET", "/api/attendance/count", Permission.ATTENDANCE_READ_ALL),
                new RbacRouteRule("GET", "/api/attendance", Permission.ATTENDANCE_READ_SELF));
        return new RbacHandlerInterceptor(authorizer, auditWriter, auditClock, rules, rbacEnabled);
    }

    @Bean
    WebMvcConfigurer rbacWebMvcConfigurer(RbacHandlerInterceptor interceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(interceptor).addPathPatterns("/api/**");
            }
        };
    }

    private JdbcTemplate createDedicatedJdbcOrFallback(
            JdbcTemplate fallback, String poolName, String username, String password) {
        if (username == null || username.isBlank()) {
            return fallback;
        }
        HikariDataSource ds = new HikariDataSource();
        ds.setPoolName(poolName);
        ds.setJdbcUrl(datasourceUrl);
        ds.setUsername(username.trim());
        ds.setPassword(password == null ? "" : password);
        ds.setMaximumPoolSize(3);
        managedAuditPools.add(ds);
        return new JdbcTemplate(ds);
    }

    @PreDestroy
    void closeAuditPools() {
        for (HikariDataSource ds : managedAuditPools) {
            ds.close();
        }
    }
}
