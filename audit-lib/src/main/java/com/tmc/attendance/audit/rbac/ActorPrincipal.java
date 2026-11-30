package com.tmc.attendance.audit.rbac;

import java.util.Objects;

/**
 * Chủ thể đang thực hiện yêu cầu (định danh + vai trò).
 */
public record ActorPrincipal(String actorId, Role role) {

    public ActorPrincipal {
        if (actorId == null || actorId.isBlank()) {
            throw new IllegalArgumentException("actorId không được rỗng");
        }
        actorId = actorId.trim();
        Objects.requireNonNull(role, "role không được null");
    }
}
