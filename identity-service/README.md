# identity-service

Tài khoản và đăng nhập, đăng ký và thu hồi thiết bị, cấp danh sách khóa thiết bị cho kiosk (ADR-08). Phục vụ trang **employee-qr-web**.

## employee-qr-web (`src/main/resources/static/`)

- `index.html`, `app.js`: đăng nhập bằng mã nhân viên + PIN, tạo cặp khóa ECDSA P-256 (`extractable: false`, lưu IndexedDB),
  gửi khóa công khai SPKI, rồi **tự ký token mỗi 15 giây, không cần mạng**.
- `sw.js`: service worker lưu sẵn trang và thư viện vẽ QR để mở được khi offline.
- WebCrypto chỉ chạy trên **HTTPS hoặc localhost**. Mở từ điện thoại thì dùng tunnel, ví dụ `cloudflared tunnel --url http://localhost:8081`.

## API

| Phương thức | Đường dẫn | Quyền |
|---|---|---|
| POST | `/api/auth/login` `{"username","password"}` → `{token, role, expiresAt}` | Công khai |
| POST | `/api/devices` `{"publicKeySpkiBase64","deviceName"}` | `REGISTER_OWN_DEVICE` (nhân viên) |
| GET | `/api/devices/me` | `VIEW_OWN_DEVICE` |
| GET | `/api/devices?employeeId=` | `VIEW_DEVICES` (HR, bảo vệ, quản trị) |
| POST | `/api/devices/{deviceId}/revoke` | `REVOKE_DEVICE` (bảo vệ, quản trị) |
| GET | `/api/device-keys` | `READ_DEVICE_KEYS` (kiosk) |
| GET | `/api/audit?limit=` | `VIEW_AUDIT_LOG` (quản trị) |

Gửi token bằng header `Authorization: Bearer <token>`. Mọi lượt đăng nhập, đăng ký, thu hồi và mọi lượt bị từ chối quyền đều ghi vào `identity.audit_log`.

## Quy tắc nghiệp vụ

- Mỗi nhân viên chỉ có một thiết bị ACTIVE; đăng ký máy mới thì máy cũ bị thu hồi.
- Chỉ nhận khóa EC P-256 dạng SPKI.
- PIN/mật khẩu băm PBKDF2-HMAC-SHA256 có salt.

## Dữ liệu demo

`identity.seed-demo-data=true` tạo nhân viên `E0001`…`E1400` (PIN `123456`) và `admin`, `hr01`, `guard01`, `sup01`, `exec01` (mật khẩu `Tmc@2026`).
Tắt ở môi trường thật.

## Phụ thuộc

`contracts`, `audit-lib`, PostgreSQL (schema `identity`). Biến môi trường `TMC_AUTH_SECRET` phải giống ở mọi service.

## Chạy và test

```bash
mvn -pl identity-service -am verify
docker compose -f infra/docker-compose.yml up --build identity-service
```
