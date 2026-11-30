# audit-lib

Thư viện dùng chung cho audit và RBAC tối thiểu (NFR-03).

## Audit

- `JdbcAuditWriter` cài `IAuditWriter`: **chỉ INSERT**, không có update hay delete. Mỗi service dùng bảng trong schema riêng
  (`identity.audit_log`, `attendance.audit_log`, `audit_log` trong SQLite của kiosk). Cấu trúc bảng: `src/main/resources/audit-schema.sql`.
- Môi trường thật: chỉ cấp quyền INSERT/SELECT trên bảng audit cho user của service.

## RBAC (`com.tmc.attendance.audit.rbac`)

| Lớp | Vai trò |
|---|---|
| `Role`, `Permission` | Vai trò theo actor của đề bài; quyền theo thao tác |
| `RbacPolicy` | Bảng vai trò → quyền, nơi duy nhất cần sửa khi đổi chính sách |
| `ITokenIssuer`, `ITokenVerifier` | Cấp và kiểm token, tách riêng (ISP) |
| `HmacAccessTokenService` | Token `base64url(v1\|subject\|ROLE\|exp).HMAC-SHA256`, khóa `TMC_AUTH_SECRET` |
| `@RequiresPermission` | Controller khai báo quyền cần có |
| `RbacInterceptor` | Kiểm token và quyền cho handler có annotation, trả 401/403, ghi audit cho cả lượt được phép lẫn bị từ chối |

Cách dùng trong một service: tạo bean `RbacInterceptor` và đăng ký vào `WebMvcConfigurer` (xem `IdentityConfig`, `KioskSecurityConfig`, `AttendanceSecurityConfig`).

Giới hạn: mọi service dùng chung một khóa HMAC. Triển khai thật nên thay bằng OIDC/JWT do IdP cấp, chỉ cần cài `ITokenVerifier` khác.

## Test

```bash
mvn -pl audit-lib -am verify
```
