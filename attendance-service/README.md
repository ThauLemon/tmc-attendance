# attendance-service

Dịch vụ trung tâm tiếp nhận sự kiện chấm công từ các kiosk qua RabbitMQ, lưu trữ bền vững vào PostgreSQL (idempotent) và cung cấp API tra cứu và hậu kiểm.

## Chức năng chính

1. **Idempotent consumer (ADR-04, NFR-02):**
   - `AttendanceEventListener` lắng nghe queue `attendance.recorded` (exchange `tmc.attendance`, quorum queue).
   - `AttendanceRecordRepository.insertIfAbsent` dùng `ON CONFLICT (transaction_id) DO NOTHING` để bỏ bản ghi gửi lặp khi kiosk mất ack.
   - Message lỗi không bị requeue vô hạn (`default-requeue-rejected: false`) mà chuyển sang dead-letter queue `attendance.recorded.dlq`.
2. **Kết luận đối soát (ADR-10):** cùng `transaction_id` gửi lại với trạng thái `CONFIRMED`/`FAILED` thì chỉ được áp lên bản ghi đang
   `PENDING_VERIFICATION` (`resolvePendingVerification`), nên gửi lặp không làm sai dữ liệu.
3. **Phát hiện QR dùng lặp giữa các kiosk (ADR-09, Issue 2):** bản ghi mới có `nonce` trùng giao dịch khác (quét cùng QR ở hai kiosk khi mất WAN)
   thì cả hai bị gắn cờ `flagged = true`, lý do `DUPLICATE_QR_NONCE`.
4. **API tra cứu (RBAC + audit vào `attendance.audit_log`):**

| Đường dẫn | Quyền |
|---|---|
| `GET /api/attendance?employeeId=<id>` | `VIEW_ATTENDANCE` (HR, quản đốc, ban điều hành) |
| `GET /api/attendance/flagged` | `VIEW_ANOMALIES` (HR, bảo vệ, quản trị, ban điều hành) |
| `GET /api/attendance/pending-verification` | `VIEW_ANOMALIES` |
| `GET /api/attendance/count` → `{"total","flagged"}` | Công khai (chỉ số tổng, không có dữ liệu cá nhân) |

Lấy token: `POST http://localhost:8081/api/auth/login` với `{"username":"hr01","password":"Tmc@2026"}`, rồi gửi `Authorization: Bearer <token>`.

## Phụ thuộc

- `contracts` (`AttendanceEvent`, `AttendanceMessaging`), `audit-lib` (RBAC, audit).
- RabbitMQ (cổng 5672) và PostgreSQL (cổng 5432, DB `attendance`, schema `attendance`).
- `TMC_AUTH_SECRET` giống identity-service.

## Cách chạy

```bash
docker compose -f infra/docker-compose.yml up --build -d          # toàn hệ thống
docker compose -f infra/docker-compose.yml up -d rabbitmq postgres  # hoặc chỉ hạ tầng, rồi chạy trong IDE
mvn -pl attendance-service spring-boot:run
```

Không cài Maven/JDK thì chạy unit test qua Docker:

```cmd
docker run --rm -v "%CD%:/src" -v m2-cache:/root/.m2 -w /src maven:3.9-eclipse-temurin-21 mvn verify
```

## Kiểm thử mất WAN và gắn cờ

Xem [docs/demo.md](../docs/demo.md), bước 2 và bước 3. Tóm tắt:

```powershell
./infra/chaos.ps1 -Action wan-down
docker compose -f infra/docker-compose.yml --profile tools run --rm --no-deps load-test --kiosk http://kiosk-1:8080 --identity http://identity-service:8080 --scans 50 --devices 25 --concurrency 10
Invoke-RestMethod http://localhost:8082/api/sync/status     # bản ghi tồn, backoff
./infra/chaos.ps1 -Action wan-up
Invoke-RestMethod http://localhost:8084/api/attendance/count
```
