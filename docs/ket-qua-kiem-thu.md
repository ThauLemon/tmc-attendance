# Kết quả kiểm thử và trạng thái cài đặt

## 1. Unit test (`mvn verify`, chạy trong CI)

| Module | Số test | Nội dung chính |
|---|---|---|
| contracts | 4 | Ký/verify QR token, parse định dạng |
| audit-lib | 9 | Token HMAC (hết hạn, giả mạo vai trò, sai khóa), RbacInterceptor (401, 403, ghi audit) |
| identity-service | 7 | Đăng nhập + audit, băm PIN có salt, đăng ký thiết bị, thu hồi máy cũ, từ chối khóa không phải P-256 |
| kiosk-agent | 24 | Write-before-open, timeout → PENDING_VERIFICATION, validator thật (9 test), đồng bộ lại khi đổi trạng thái (SQLite thật), backoff, recovery, simulator, giải mã QR từ ảnh |
| attendance-service | 4 | Idempotent theo transactionId, gắn cờ nonce trùng, áp kết luận đối soát |
| load-test | 5 | p95, chia lượt, chỉ tính CONFIRMED, parse tham số |
| **Tổng** | **53** | Tất cả đạt (JDK 21, Maven 3.9.9, ngày 30/11/2026) |

## 2. Load test NFR-01 (kiosk ≤ 2 giây lúc cao điểm)

Chạy `load-test` vào **kiosk-agent thật** (validator thật, SQLite thật, turnstile giả lập 50 ms), 30/11/2026, trên laptop Windows.
Vì máy chạy thử không có Docker, identity-service được thay bằng server giả cùng API chỉ để cấp khóa; RabbitMQ **không chạy**,
nên kiểm thử này đồng thời là tình huống **mất WAN** (sync worker liên tục backoff).

| Chỉ số | Giá trị |
|---|---|
| Số lượt | 800 (200 thiết bị, mỗi thiết bị IN/OUT xen kẽ, token ký mới mỗi lượt) |
| Độ đồng thời | 40 |
| CONFIRMED | **800 / 800** |
| Lỗi kết nối | 0 |
| Thời gian | 2,5 giây (≈ 315 lượt/giây) |
| p50 / p95 / p99 / max | 89 / **281** / 407 / 949 ms |
| NFR-01 (p95 ≤ 2000 ms) | **ĐẠT** |

Tải thật là 800 lượt trong 30 phút mỗi nhà máy (≈ 0,44 lượt/giây). Bài test nén 800 lượt vào 2,5 giây, tức khắt khe hơn tải thật
khoảng 700 lần. **Nhóm cần chạy lại trên docker-compose đầy đủ** và cập nhật bảng này:
`docker compose -f infra/docker-compose.yml --profile tools run --rm load-test`.

## 3. Kiểm thử bảo mật QR đầu-cuối (WebCrypto ↔ Java)

Đăng ký thiết bị và sinh QR trên trang employee-qr-web thật (trình duyệt Chromium), rồi gửi token vào kiosk thật:

| Tình huống | Kết quả kiosk | Yêu cầu |
|---|---|---|
| Token do trình duyệt ký, lượt đầu | `CONFIRMED`, 57 ms | ADR-08: chữ ký P1363 WebCrypto verify được bằng Java |
| Dùng lại đúng token đó | Từ chối: "QR này đã được dùng" | Issue 2: nonce dùng một lần |
| Sửa một ký tự giữa chữ ký | Từ chối: "Chữ ký QR không hợp lệ" | Issue 2: không giả được QR |
| Token mới, quét IN lần hai | Từ chối: "Anti-passback: nhân viên đang ở trong" | Anti-passback |
| Token mới, quét OUT | `CONFIRMED`, 64 ms | |
| Token cũ 44 giây (như ảnh chụp màn hình) | Từ chối: "QR đã hết hạn (44 giây)" | Issue 2 |
| Gọi API đối soát không có token | HTTP 401 | RBAC |
| Không có RabbitMQ | Cổng vẫn mở; `/api/sync/status` báo bản ghi tồn và backoff | Issue 1, NFR-02 |

## 4. Kịch bản chưa chạy được trên máy kiểm thử (cần Docker)

Các kịch bản dưới đây đã có lệnh trong [demo.md](demo.md), nhưng **chưa chạy** vì máy kiểm thử không có Docker.
Nhóm chạy và điền kết quả trước khi nộp:

- [ ] Cắt WAN bằng `infra/chaos.ps1 -Action wan-down`, quét 50 lượt, nối lại → trung tâm có đủ 50 bản ghi, không trùng.
- [ ] Kill kiosk giữa giao dịch (`-Action kill-kiosk`) → bản ghi PENDING được đối soát khi khởi động lại.
- [ ] Quét cùng QR ở kiosk-1 và kiosk-2 khi mất WAN → bản ghi thứ hai bị gắn cờ `DUPLICATE_QR_NONCE`.
- [ ] Simulator TIMEOUT → bảo vệ kết luận → trung tâm chuyển từ PENDING_VERIFICATION sang CONFIRMED.
- [ ] Load test trên docker-compose đầy đủ (mục 2).

## 5. Phần nào đã cài đặt, phần nào chỉ thiết kế

| Phần | Trạng thái |
|---|---|
| Luồng ghi nhận ra vào end-to-end (điện thoại → kiosk → RabbitMQ → PostgreSQL) | Đã cài đặt |
| QR gắn thiết bị, sinh offline (ADR-08) | Đã cài đặt |
| Nonce một lần, anti-passback | Đã cài đặt, phạm vi **từng kiosk** |
| Store-and-forward, publisher confirm, backoff, DLQ, quorum queue | Đã cài đặt |
| Đối soát turnstile chưa xác định (ADR-10) | Đã cài đặt (tự động + bảo vệ qua API) |
| Gắn cờ QR dùng lặp giữa các kiosk | Đã cài đặt (phát hiện khi đồng bộ) |
| RBAC tối thiểu + audit chỉ INSERT | Đã cài đặt (token HMAC dùng chung khóa) |
| Site Edge Node (ADR-09) | **Chỉ thiết kế** |
| Giao diện đối soát cho bảo vệ | Chỉ có API, chưa có màn hình |
| PIN/sinh trắc học trước khi hiện QR | Chỉ thiết kế |
| Xuất dữ liệu sang HR/Payroll, báo cáo tháng | Thiết kế ở M1, không code ở M2 |
| Đăng nhập SSO/OIDC thật | Chỉ thiết kế (thay `HmacAccessTokenService` qua `ITokenVerifier`) |

## 6. Truy vết NFR → code → kiểm thử

| NFR | Cơ chế | Code | Kiểm thử |
|---|---|---|---|
| NFR-01: kiosk ≤ 2 giây | Kiểm QR cục bộ, không gọi mạng; đồng bộ chạy nền | `SignedQrValidator`, `AccessService`, `AttendanceSyncWorker` | Load test p95 = 281 ms |
| NFR-02: không mất bản ghi | Write-before-open, store-and-forward, publisher confirm, idempotent consumer, đồng bộ lại khi đổi trạng thái | `SqliteAttendanceStore`, `RabbitAttendancePublisher`, `AttendanceEventListener` | `AccessServiceTest`, `SqliteAttendanceStoreTest`, `AttendanceSyncWorkerTest`, kịch bản cắt WAN |
| NFR-03: RBAC + audit | `@RequiresPermission`, `RbacPolicy`, `RbacInterceptor`, `JdbcAuditWriter` chỉ INSERT | `audit-lib/` | `RbacInterceptorTest`, `AuthServiceTest` |
| NFR-04: bảo vệ dữ liệu cá nhân | API trả dữ liệu cá nhân đều cần quyền và được audit; PIN băm PBKDF2; QR không chứa mã nhân viên, chỉ chứa deviceId | `AttendanceQueryController`, `PasswordHasher`, `QrToken` | `RbacInterceptorTest`, `AuthServiceTest` |
