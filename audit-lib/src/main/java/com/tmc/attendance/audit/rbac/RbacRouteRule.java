package com.tmc.attendance.audit.rbac;

import java.util.Locale;
import java.util.Objects;
import org.springframework.util.AntPathMatcher;

/**
 * Quy tắc ánh xạ một endpoint HTTP (method + path pattern) sang {@link Permission} yêu cầu.
 */
public record RbacRouteRule(String httpMethod, String pathPattern, Permission requiredPermission) {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    public RbacRouteRule {
        if (httpMethod == null || httpMethod.isBlank()) {
            throw new IllegalArgumentException("httpMethod không được rỗng");
        }
        if (pathPattern == null || pathPattern.isBlank()) {
            throw new IllegalArgumentException("pathPattern không được rỗng");
        }
        httpMethod = httpMethod.trim().toUpperCase(Locale.ROOT);
        pathPattern = pathPattern.trim();
        Objects.requireNonNull(requiredPermission, "requiredPermission không được null");
    }

    public boolean matches(String method, String path) {
        if (method == null || path == null) {
            return false;
        }
        boolean methodMatch = "*".equals(httpMethod) || httpMethod.equalsIgnoreCase(method);
        return methodMatch && MATCHER.match(pathPattern, path);
    }
}
