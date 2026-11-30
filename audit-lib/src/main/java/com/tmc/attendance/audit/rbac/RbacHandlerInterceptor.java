package com.tmc.attendance.audit.rbac;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Spring MVC {@link HandlerInterceptor} thực thi RBAC tối thiểu theo danh sách {@link RbacRouteRule} (OCP, DIP).
 *
 * <p>Cơ chế fail-closed:
 * <ul>
 *   <li>Thiếu hoặc sai định dạng header {@code X-Actor-Id} / {@code X-Actor-Role} → HTTP 401 + ghi audit {@code RBAC_UNAUTHENTICATED}.</li>
 *   <li>Vai trò không đủ quyền (hoặc {@code EMPLOYEE} cố đọc chấm công của người khác) → HTTP 403 + ghi audit {@code RBAC_DENIED}.</li>
 * </ul>
 */
public class RbacHandlerInterceptor implements HandlerInterceptor {

    public static final String ACTION_RBAC_UNAUTHENTICATED = "RBAC_UNAUTHENTICATED";

    private final IRbacAuthorizer authorizer;
    private final IAuditWriter auditWriter;
    private final Clock clock;
    private final List<RbacRouteRule> rules;
    private final boolean enabled;

    public RbacHandlerInterceptor(
            IRbacAuthorizer authorizer,
            IAuditWriter auditWriter,
            Clock clock,
            List<RbacRouteRule> rules,
            boolean enabled) {
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer không được null");
        this.auditWriter = Objects.requireNonNull(auditWriter, "auditWriter không được null");
        this.clock = Objects.requireNonNull(clock, "clock không được null");
        this.rules = List.copyOf(Objects.requireNonNull(rules, "rules không được null"));
        this.enabled = enabled;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!enabled) {
            return true;
        }

        String method = request.getMethod();
        String path = request.getRequestURI();
        RbacRouteRule matchedRule = findMatchingRule(method, path);
        if (matchedRule == null) {
            return true;
        }

        String actorId = request.getHeader(RbacHttpHeaders.ACTOR_ID);
        String rawRole = request.getHeader(RbacHttpHeaders.ACTOR_ROLE);
        ActorPrincipal actor;
        try {
            if (actorId == null || actorId.isBlank() || rawRole == null || rawRole.isBlank()) {
                throw new IllegalArgumentException("Thiếu header xác thực X-Actor-Id hoặc X-Actor-Role");
            }
            actor = new ActorPrincipal(actorId, Role.parse(rawRole));
        } catch (IllegalArgumentException e) {
            auditWriter.write(new AuditRecord(
                    clock.instant(),
                    actorId == null || actorId.isBlank() ? "anonymous" : actorId.trim(),
                    ACTION_RBAC_UNAUTHENTICATED,
                    method + " " + path,
                    e.getMessage()));
            writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", e.getMessage());
            return false;
        }

        String target = method + " " + path;
        try {
            authorizer.authorize(actor, matchedRule.requiredPermission(), target);
        } catch (RbacAccessDeniedException e) {
            writeJsonError(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", e.getMessage());
            return false;
        }

        if (matchedRule.requiredPermission() == Permission.ATTENDANCE_READ_SELF
                && !authorizer.isAllowed(actor.role(), Permission.ATTENDANCE_READ_ALL)) {
            String requestedEmployeeId = request.getParameter("employeeId");
            if (requestedEmployeeId == null || !requestedEmployeeId.trim().equals(actor.actorId())) {
                String detail = "role=" + actor.role() + ", self-only violation, requestedEmployeeId="
                        + requestedEmployeeId;
                auditWriter.write(new AuditRecord(
                        clock.instant(),
                        actor.actorId(),
                        DefaultRbacAuthorizer.ACTION_RBAC_DENIED,
                        target,
                        detail));
                writeJsonError(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN",
                        "Nhân viên chỉ được tra cứu lịch sử chấm công của chính mình");
                return false;
            }
        }

        request.setAttribute(RbacHttpHeaders.ACTOR_ATTR, actor);
        return true;
    }

    private RbacRouteRule findMatchingRule(String method, String path) {
        for (RbacRouteRule rule : rules) {
            if (rule.matches(method, path)) {
                return rule;
            }
        }
        return null;
    }

    private static void writeJsonError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        String escaped = message == null ? "" : message.replace("\\", "\\\\").replace("\"", "\\\"");
        response.getWriter().write("{\"error\":\"" + code + "\",\"message\":\"" + escaped + "\"}");
    }
}
