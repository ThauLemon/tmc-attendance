# TMC Attendance: hệ thống chấm công QR (BTL M2)

Code cho luồng ghi nhận ra vào end-to-end: điện thoại → kiosk → RabbitMQ → attendance-service → PostgreSQL.
Kiến trúc giữ nguyên M1 (Service-based, xử lý tại kiosk, hàng đợi), bổ sung ADR-08 đến ADR-10.

- QR **gắn thiết bị**, điện thoại tự ký mỗi 15 giây, **không cần mạng** (ADR-08).
- Kiosk kiểm QR cục bộ: chữ ký thiết bị, hạn dùng, nonce dùng một lần, anti-passback. Mất WAN vẫn mở cổng.
- Store-and-forward với publisher confirm, consumer idempotent: không mất, không trùng bản ghi.
- Turnstile timeout hoặc kiosk sập giữa giao dịch: đối soát tự động và bởi bảo vệ (ADR-10).
- RBAC tối thiểu và nhật ký kiểm toán chỉ ghi thêm ở mọi service.

## Video demo

https://youtu.be/TQhxeL7Mk7g

## Chạy toàn hệ thống bằng một lệnh

Cần Docker Desktop. Không cần cài Java hay Maven để chạy.

```bash
docker compose -f infra/docker-compose.yml up --build
```

| Thành phần | Địa chỉ |
|---|---|
| Trang QR nhân viên (employee-qr-web) | http://localhost:8081 (đăng nhập `E0001` / PIN `123456`) |
| kiosk-1 (màn hình kiosk) | http://localhost:8082 |
| kiosk-2 | http://localhost:8083 |
| attendance-service | http://localhost:8084 |
| RabbitMQ (quản lý) | http://localhost:15672 (tmc / tmc) |
| PostgreSQL | localhost:5432, DB `attendance` (tmc / tmc) |

Tài khoản demo, lệnh từng bước demo và cách lấy token: **[docs/demo.md](docs/demo.md)**.

### Thử nhanh

1. Mở http://localhost:8081, đăng nhập `E0001` / `123456`, trang hiện QR đổi mỗi 15 giây.
2. Mở http://localhost:8082, bật camera và quét QR (hoặc dán "Token dạng chữ" vào ô nhập).
3. `curl http://localhost:8084/api/attendance/count` → `total` tăng sau khoảng 2 giây.

WebCrypto chỉ chạy trên HTTPS hoặc localhost. Mở trang QR từ điện thoại thì dùng tunnel, ví dụ `cloudflared tunnel --url http://localhost:8081`.

## Build và test khi phát triển

Cần JDK 21 và Maven 3.9.

```bash
mvn verify                      # build + 53 unit test
mvn -pl kiosk-agent -am verify  # chỉ một module và các module nó phụ thuộc
```

### Load test và chaos

```bash
docker compose -f infra/docker-compose.yml --profile tools run --rm load-test   # 800 lượt, in p95
```

```powershell
./infra/chaos.ps1 -Action wan-down       # cắt WAN (tách RabbitMQ khỏi mạng)
./infra/chaos.ps1 -Action wan-up         # nối lại
./infra/chaos.ps1 -Action kill-kiosk -Kiosk kiosk-1 -RecoverySeconds 10
```

Linux/macOS: `./infra/chaos.sh wan-down`, `./infra/chaos.sh wan-up`, `./infra/chaos.sh kill-kiosk kiosk-1 10`.

Chạy một service từ IDE: bật RabbitMQ và PostgreSQL trước bằng
`docker compose -f infra/docker-compose.yml up rabbitmq postgres`, rồi chạy lớp `*Application`.

## Tài liệu

| Tài liệu | Nội dung |
|---|---|
| [docs/adr/](docs/adr/README.md) | ADR-08 (QR gắn thiết bị), ADR-09 (Site Edge Node, chỉ thiết kế), ADR-10 (turnstile chưa xác định) |
| [docs/kien-truc-views.md](docs/kien-truc-views.md) | Module view, C&C view, sequence, allocation view (deployment, implementation, work assignment) |
| [docs/solid.md](docs/solid.md) | SOLID trỏ vào lớp và file thật |
| [docs/ket-qua-kiem-thu.md](docs/ket-qua-kiem-thu.md) | Unit test, load test (p95), kiểm thử bảo mật QR, phần đã cài và chỉ thiết kế, truy vết NFR |
| [docs/huong-dan-chay-demo.md](docs/huong-dan-chay-demo.md) | Hướng dẫn chạy demo chi tiết cho người mới: từng kịch bản, lệnh, kết quả đúng, xử lý sự cố |
| [docs/demo.md](docs/demo.md) | Kịch bản demo từng bước (bản tóm tắt) |
| [docs/reflection-nhap.md](docs/reflection-nhap.md) | Bản nháp Reflection |

## Cấu trúc repo

| Thư mục | Nội dung | README |
|---|---|---|
| `contracts/` | Interface, DTO, định dạng QR token, `QrTokenSigner`, tên exchange/queue | [contracts](contracts/README.md) |
| `audit-lib/` | `JdbcAuditWriter` (chỉ INSERT), RBAC: token, `RbacPolicy`, `RbacInterceptor` | [audit-lib](audit-lib/README.md) |
| `identity-service/` | Đăng nhập, đăng ký/thu hồi thiết bị, danh sách khóa cho kiosk; trang `employee-qr-web` | [identity-service](identity-service/README.md) |
| `kiosk-agent/` | `AccessService`, validator QR (`qr/`), SQLite, đồng bộ, đối soát, simulator, giao diện kiosk | [kiosk-agent](kiosk-agent/README.md) |
| `attendance-service/` | Consumer idempotent, PostgreSQL, API tra cứu, gắn cờ QR dùng lặp | [attendance-service](attendance-service/README.md) |
| `load-test/` | Load test 800 lượt, ký token thật, đo p95 | [load-test](load-test/README.md) |
| `infra/` | docker-compose, script chaos (cắt WAN, kill kiosk) | |
| `docs/` | ADR, view kiến trúc, SOLID, kết quả kiểm thử, demo | |

## Phần đã cài đặt và phần chỉ thiết kế

Đã cài: toàn bộ luồng ghi nhận ra vào, QR gắn thiết bị, các luật kiểm QR, store-and-forward, đối soát ADR-10, gắn cờ QR dùng lặp, RBAC + audit.
Chỉ thiết kế: **Site Edge Node (ADR-09)**, màn hình đối soát cho bảo vệ (đã có API), PIN/sinh trắc học trước khi hiện QR,
xuất dữ liệu sang HR/Payroll. Chi tiết: [docs/ket-qua-kiem-thu.md](docs/ket-qua-kiem-thu.md#5-phần-nào-đã-cài-đặt-phần-nào-chỉ-thiết-kế).

## Quy tắc làm việc

- Không push thẳng lên `main`. Mỗi việc một feature branch, mở PR.
- Mỗi PR: một người review logic, Anh review SOLID. CI phải xanh.
- Đổi `contracts/` sau khi đã chốt thì phải báo cả nhóm và cập nhật ADR liên quan.
- Tên component, interface, mã ADR trong code phải trùng với report.
