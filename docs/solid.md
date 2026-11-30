# Áp dụng SOLID trong code

Mỗi nguyên lý trỏ vào lớp và file có thật trong repo. Đường dẫn rút gọn: `kiosk/` = `kiosk-agent/src/main/java/com/tmc/attendance/kiosk/`,
`identity/` = `identity-service/src/main/java/com/tmc/attendance/identity/`, `rbac/` = `audit-lib/src/main/java/com/tmc/attendance/audit/rbac/`,
`contracts/` = `contracts/src/main/java/com/tmc/attendance/contracts/`.

## S: Single Responsibility

| Lớp | Một lý do để thay đổi |
|---|---|
| `kiosk/AccessService.java` | Thứ tự một lượt quét: kiểm QR → ghi PENDING → mở cổng → cập nhật trạng thái. Không biết QR được kiểm thế nào, lưu ở đâu, gửi đi ra sao |
| `kiosk/AttendanceSyncWorker.java` | Chỉ đẩy bản ghi lên trung tâm và backoff khi lỗi |
| `kiosk/PendingTransactionRecovery.java` | Chỉ đối soát giao dịch chưa xác định (ADR-10) |
| `kiosk/qr/FreshnessRule.java`, `DeviceSignatureRule.java`, `AntiPassbackRule.java`, `NonceReplayRule.java` | Mỗi lớp một luật kiểm QR |
| `kiosk/qr/DeviceKeySyncJob.java` vs `SqliteDeviceKeyDirectory.java` | Một lớp lo lịch đồng bộ, một lớp lo lưu và tra khóa |
| `rbac/RbacInterceptor.java` | Kiểm quyền và ghi audit; controller không tự kiểm quyền |
| `identity/account/PasswordHasher.java` | Chỉ băm và so mật khẩu |

## O: Open/Closed

- **Chuỗi luật QR.** `SignedQrValidator` nhận `List<QrValidationRule>` do Spring tiêm theo `@Order`. Thêm luật mới (ví dụ chặn ngoài giờ ca)
  là thêm một lớp `@Component` cài `QrValidationRule`, không sửa `SignedQrValidator`.
  File: `kiosk/qr/SignedQrValidator.java`, `kiosk/qr/QrValidationRule.java`.
- **Bảng quyền.** `rbac/RbacPolicy.java` là nơi duy nhất ánh xạ vai trò → quyền. Controller chỉ khai báo
  `@RequiresPermission(Permission.X)`, nên đổi chính sách không sửa controller.
- **Contracts mở rộng không phá cũ.** `IGateController.getStatus` và `IAttendanceStore.markSynced(AttendanceEvent)` là `default` method:
  các cài đặt và test cũ vẫn biên dịch được.

## L: Liskov Substitution

- `kiosk/TurnstileSimulator.java` cài `IGateController`; adapter phần cứng thật sau này thay vào mà `AccessService` và
  `PendingTransactionRecovery` không đổi. Simulator tuân đúng hợp đồng: `open` idempotent theo `transactionId`,
  `getStatus` trả `TIMEOUT` khi chưa biết (`TurnstileSimulatorTest`).
- `SignedQrValidator` thay `StubQrValidator` của skeleton (đã xóa) mà không sửa `AccessService`: cùng hợp đồng `IQrValidator`
  (trả `ValidationResult`, không ném exception với token sai).
- `HmacAccessTokenService` có thể được thay bằng bộ kiểm JWT/OIDC cài `ITokenVerifier`.

## I: Interface Segregation

| Interface | Ai dùng | Tách vì |
|---|---|---|
| `rbac/ITokenIssuer` / `rbac/ITokenVerifier` | identity-service cấp token; attendance-service chỉ kiểm (`AttendanceSecurityConfig` chỉ khai báo `ITokenVerifier`) | Service chỉ kiểm token không cần quyền cấp token |
| `contracts/IAuditWriter` | Mọi service | Chỉ có `write`; đọc nhật ký là việc riêng của `identity/audit/AuditLogController.java` |
| `kiosk/qr/IDeviceKeyDirectory` vs `IDeviceKeySource` | Validator chỉ tra; job đồng bộ mới tải | Validator không cần biết mạng |
| `kiosk/qr/INonceRegistry`, `IPresenceTracker` | Mỗi luật một interface hẹp | Thay riêng từng phần bằng Site Edge Node (ADR-09) |
| `contracts/IAttendanceStore` vs `IAttendancePublisher` | Kho cục bộ vs gửi lên trung tâm | Mất WAN chỉ ảnh hưởng publisher |

## D: Dependency Inversion

- `kiosk/AccessService.java` chỉ phụ thuộc `IQrValidator`, `IGateController`, `IAttendanceStore` trong `contracts/`.
  `AccessServiceTest` chạy bằng lambda giả, không cần Spring, SQLite hay RabbitMQ.
- `identity/device/DeviceRegistrationService.java` phụ thuộc `IDeviceRepository` và `IAuditWriter`;
  `DeviceRegistrationServiceTest` dùng repository trong bộ nhớ.
- `rbac/RbacInterceptor.java` nhận `ITokenVerifier`, `RbacPolicy`, `IAuditWriter` qua constructor.
- Composition root (nơi chọn cài đặt cụ thể): `identity/config/IdentityConfig.java`, `kiosk/KioskSecurityConfig.java`,
  `attendance-service/.../AttendanceSecurityConfig.java`.
- ADR-09 tận dụng DIP: gắn Site Edge Node chỉ là đổi cài đặt của `IDeviceKeySource`, `INonceRegistry`, `IPresenceTracker`.

## Bằng chứng kiểm thử

53 unit test chạy trong CI (`mvn verify`). Phần lớn test lớp nghiệp vụ bằng cài đặt giả của interface, chính là lợi ích trực tiếp của DIP.
