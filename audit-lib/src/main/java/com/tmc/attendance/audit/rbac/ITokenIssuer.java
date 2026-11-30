package com.tmc.attendance.audit.rbac;

import java.time.Duration;
import java.time.Instant;

/** Cấp access token. Chỉ identity-service và kiosk (token máy của chính nó) cần interface này (ISP). */
public interface ITokenIssuer {

    String issue(AuthPrincipal principal, Instant now, Duration ttl);
}
