# kiosk-agent

Phần mềm tại mỗi cổng: kiểm QR, ghi bản ghi trước khi mở cổng, điều khiển turnstile, đồng bộ lên trung tâm. Mọi bước quyết định mở cổng
chạy cục bộ, nên mất WAN không làm chậm hay dừng cổng.

## Luồng một lượt quét

`KioskController` → `AccessService`:
1. `SignedQrValidator` (`qr/`): parse token → danh sách khóa còn mới → tra khóa theo `deviceId` → `FreshnessRule` → `DeviceSignatureRule` → `AntiPassbackRule` → `NonceReplayRule`.
2. `SqliteAttendanceStore.saveBeforeOpen`: ghi `PENDING` (write-before-open).
3. `TurnstileSimulator.open` → `CONFIRMED` / `PENDING_VERIFICATION` / `FAILED`.

Chạy nền: `AttendanceSyncWorker` (store-and-forward, publisher confirm, backoff 2 → 60 giây), `DeviceKeySyncJob` (tải khóa mỗi 30 giây),
`PendingTransactionRecovery` (ADR-10), `SqliteNonceRegistry.purgeExpired`.

## Interface (trong `contracts/` và `qr/`)

| Interface | Cài đặt |
|---|---|
| `IQrValidator` | `qr/SignedQrValidator` |
| `IGateController` | `TurnstileSimulator` (thay bằng adapter phần cứng) |
| `IAttendanceStore` | `SqliteAttendanceStore` |
| `IAttendancePublisher` | `RabbitAttendancePublisher` |
| `IDeviceKeyDirectory`, `IDeviceKeySource` | `SqliteDeviceKeyDirectory`, `IdentityServiceDeviceKeySource` |
| `INonceRegistry`, `IPresenceTracker` | `SqliteNonceRegistry`, `SqlitePresenceTracker` |

## API

| Phương thức | Đường dẫn | Quyền |
|---|---|---|
| POST | `/api/scan` `{"token":"v1....","direction":"IN"}` | Công khai (màn hình kiosk) |
| POST | `/api/qr/decode` (ảnh JPEG) | Công khai |
| GET/POST | `/api/simulator/mode?value=OK\|TIMEOUT\|FAULT` | Công khai (chỉ demo) |
| GET | `/api/sync/status` | Công khai |
| GET | `/api/device-keys/status`, POST `/api/device-keys/refresh` | Công khai |
| GET | `/api/verification` | `RESOLVE_GATE_VERIFICATION` (bảo vệ) |
| POST | `/api/verification/{transactionId}/resolve?result=CONFIRMED\|FAILED` | `RESOLVE_GATE_VERIFICATION` |

## Cấu hình chính (`application.yml`, biến môi trường)

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `kiosk.kiosk-id`, `kiosk.site-id` | `kiosk-local`, `site-01` | |
| `kiosk.qr.ttl`, `kiosk.qr.clock-skew` | 15s, 3s | Token cũ hơn 18 giây bị từ chối |
| `kiosk.qr.max-key-list-age` | 24h | Mất đồng bộ lâu hơn thì ngừng tự mở cổng |
| `kiosk.identity.base-url` | `http://localhost:8081` | `KIOSK_IDENTITY_BASEURL` |
| `tmc.auth.secret` | khóa dev | `TMC_AUTH_SECRET`, dùng chung với identity-service |

## Phụ thuộc

`contracts`, `audit-lib`, SQLite (JdbcTemplate, một connection, WAL), RabbitMQ, identity-service (chỉ để tải khóa).

## Chạy và test

```bash
mvn -pl kiosk-agent -am verify
docker compose -f infra/docker-compose.yml up --build kiosk-1
```
