package com.tmc.attendance.audit.rbac;

import java.time.Instant;
import java.util.Optional;

/** Kiểm access token. Service nào bảo vệ API đều cần, nhưng không cần quyền cấp token (ISP). */
public interface ITokenVerifier {

    /** @return principal nếu token đúng chữ ký và chưa hết hạn, rỗng nếu không. */
    Optional<AuthPrincipal> verify(String token, Instant now);
}
