package com.tmc.attendance.audit.rbac;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Kiểm quyền cho mọi handler có {@link RequiresPermission} và ghi audit cho cả lượt được phép lẫn bị từ chối
 * (NFR: RBAC kèm audit logging đầy đủ). Controller không tự kiểm quyền (SRP).
 *
 * <p>Phụ thuộc ITokenVerifier, RbacPolicy và IAuditWriter qua constructor, nên đổi cách xác thực hay
 * nơi ghi audit không phải sửa lớp này (DIP).
 */
public class RbacInterceptor implements HandlerInterceptor {

    /** Tên attribute chứa AuthPrincipal sau khi qua kiểm quyền; controller đọc bằng {@link #principal}. */
    public static final String PRINCIPAL_ATTRIBUTE = RbacInterceptor.class.getName() + ".principal";

    private static final Logger log = LoggerFactory.getLogger(RbacInterceptor.class);
    private static final String BEARER = "Bearer ";

    private final ITokenVerifier verifier;
    private final RbacPolicy policy;
    private final IAuditWriter auditWriter;
    private final Clock clock;

    public RbacInterceptor(ITokenVerifier verifier, RbacPolicy policy, IAuditWriter auditWriter, Clock clock) {
        this.verifier = verifier;
        this.policy = policy;
        this.auditWriter = auditWriter;
        this.clock = clock;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequiresPermission required = method.getMethodAnnotation(RequiresPermission.class);
        if (required == null) {
            return true;
        }
        String target = request.getMethod() + " " + request.getRequestURI();

        String header = request.getHeader("Authorization");
        Optional<AuthPrincipal> principal = header != null && header.startsWith(BEARER)
                ? verifier.verify(header.substring(BEARER.length()).trim(), clock.instant())
                : Optional.empty();
        if (principal.isEmpty()) {
            audit("anonymous", "DENIED_UNAUTHENTICATED", target, required.value().name());
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Cần đăng nhập");
            return false;
        }

        AuthPrincipal caller = principal.get();
        if (!policy.isAllowed(caller.role(), required.value())) {
            audit(caller.subject(), "DENIED_" + required.value().name(), target, "role=" + caller.role());
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Không có quyền " + required.value());
            return false;
        }

        request.setAttribute(PRINCIPAL_ATTRIBUTE, caller);
        audit(caller.subject(), required.value().name(), target, "role=" + caller.role());
        return true;
    }

    /** Lấy principal đã được interceptor xác thực cho request hiện tại. */
    public static AuthPrincipal principal(HttpServletRequest request) {
        Object value = request.getAttribute(PRINCIPAL_ATTRIBUTE);
        if (value instanceof AuthPrincipal p) {
            return p;
        }
        throw new IllegalStateException("Handler không được bảo vệ bởi RbacInterceptor");
    }

    private void audit(String actor, String action, String target, String detail) {
        try {
            auditWriter.write(new AuditRecord(clock.instant(), actor, action, target, detail));
        } catch (RuntimeException e) {
            // Không để lỗi ghi audit làm sập API; log để vận hành phát hiện.
            log.error("Không ghi được audit {} {} {}", actor, action, target, e);
        }
    }
}
