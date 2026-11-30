package com.tmc.attendance.audit.rbac;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import java.time.Clock;
import java.util.Objects;

/**
 * Cài đặt mặc định của {@link IRbacAuthorizer} (SRP, OCP, DIP).
 *
 * <p>Chỉ phụ thuộc {@link RbacPolicy}, {@link IAuditWriter} và {@link Clock} truyền qua constructor.
 * Mọi hành vi vượt quyền đều tự động ghi nhật ký kiểm toán bất biến {@code RBAC_DENIED}.
 */
public class DefaultRbacAuthorizer implements IRbacAuthorizer {

    public static final String ACTION_RBAC_DENIED = "RBAC_DENIED";

    private final RbacPolicy policy;
    private final IAuditWriter auditWriter;
    private final Clock clock;

    public DefaultRbacAuthorizer(RbacPolicy policy, IAuditWriter auditWriter, Clock clock) {
        this.policy = Objects.requireNonNull(policy, "policy không được null");
        this.auditWriter = Objects.requireNonNull(auditWriter, "auditWriter không được null");
        this.clock = Objects.requireNonNull(clock, "clock không được null");
    }

    public DefaultRbacAuthorizer(IAuditWriter auditWriter, Clock clock) {
        this(RbacPolicy.defaultPolicy(), auditWriter, clock);
    }

    @Override
    public boolean isAllowed(Role role, Permission permission) {
        return policy.allows(role, permission);
    }

    @Override
    public void authorize(ActorPrincipal actor, Permission permission, String target) {
        Objects.requireNonNull(actor, "actor không được null");
        Objects.requireNonNull(permission, "permission không được null");
        if (!policy.allows(actor.role(), permission)) {
            auditWriter.write(new AuditRecord(
                    clock.instant(),
                    actor.actorId(),
                    ACTION_RBAC_DENIED,
                    target,
                    "role=" + actor.role() + ", required=" + permission));
            throw new RbacAccessDeniedException(actor.actorId(), actor.role(), permission, target);
        }
    }

    @Override
    public void authorizeAndAudit(ActorPrincipal actor, Permission permission, String action,
                                  String target, String detail) {
        authorize(actor, permission, target);
        auditWriter.write(new AuditRecord(
                clock.instant(),
                actor.actorId(),
                action,
                target,
                detail));
    }
}
