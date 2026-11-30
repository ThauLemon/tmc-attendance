# Mục 5 (Bản nháp báo cáo M2): Áp dụng SOLID, Kiểm toán bất biến (`audit-lib`), RBAC tối thiểu và ADR bổ sung

> Tài liệu này tổng hợp nội dung Mục 5 do **Nguyễn Hoàng Anh** phụ trách, đối chiếu trực tiếp với mã nguồn trong repository `tmc-attendance/`. Tên module, lớp, giao diện và mã ADR khớp 100% với code.

---

## 5.1. Nguyên tắc tổ chức module và hợp đồng (`contracts/`)

Hệ thống giữ nguyên kiến trúc Service-based từ M1 (gồm `identity-service`, `kiosk-agent`, `attendance-service`) và tách riêng hai thư viện dùng chung:
- **`contracts/`**: Chứa toàn bộ giao diện ranh giới (`IQrValidator`, `IGateController`, `IAttendanceStore`, `IAttendancePublisher`, `IAuditWriter`), DTO bất biến (Java `record`: `AttendanceEvent`, `AuditRecord`, `DeviceKey`, `QrToken`, `ValidationResult`), hằng số hàng đợi (`AttendanceMessaging`) và tiện ích ký/kiểm chữ ký (`QrTokenSigner`).
- **`audit-lib/`**: Chứa cài đặt kiểm toán bất biến (`JdbcAuditWriter`, `IAuditReader`, `JdbcAuditReader`) và bộ RBAC tối thiểu (`Role`, `Permission`, `ActorPrincipal`, `RbacPolicy`, `IRbacAuthorizer`, `DefaultRbacAuthorizer`, `RbacRouteRule`, `RbacHandlerInterceptor`).

Cách phân rã này bảo đảm các dịch vụ không phụ thuộc chéo vào cài đặt nội bộ của nhau mà chỉ giao tiếp qua `contracts/`, đồng thời cho phép từng thành viên phát triển và kiểm thử đơn vị độc lập.

---

## 5.2. Minh chứng áp dụng 5 nguyên lý SOLID trong mã nguồn

### 5.2.1. Bảng ánh xạ minh chứng áp dụng tốt

| Nguyên lý | File & Class / Interface minh chứng | Giải thích áp dụng thực tế |
|---|---|---|
| **S — Single Responsibility Principle (SRP)** | `kiosk-agent/.../AccessService.java`<br>`kiosk-agent/.../AttendanceSyncWorker.java`<br>`kiosk-agent/.../PendingTransactionRecovery.java`<br>`kiosk-agent/.../SyncStatusController.java` (nhánh `dung`)<br>`contracts/.../QrToken.java` & `QrTokenSigner.java`<br>`audit-lib/.../RbacPolicy.java` & `DefaultRbacAuthorizer.java` | Mỗi lớp chỉ có một lý do để thay đổi: `AccessService` chỉ điều phối quét tại cổng; `AttendanceSyncWorker` chỉ lo đồng bộ store-and-forward; `PendingTransactionRecovery` chỉ đối soát giao dịch dở dang; `QrToken` lo cấu trúc/parse còn `QrTokenSigner` lo mật mã ECDSA; `RbacPolicy` chỉ giữ ma trận quyền còn `DefaultRbacAuthorizer` thực thi kiểm tra và ghi audit. |
| **O — Open/Closed Principle (OCP)** | `kiosk-agent/.../AccessService.java` + `contracts/.../IQrValidator.java`<br>`kiosk-agent/.../AttendanceSyncWorker.java` + `contracts/.../IAttendancePublisher.java`<br>`audit-lib/.../RbacPolicy.java` + `RbacHandlerInterceptor.java`<br>`attendance-service/.../AuditRbacConfig.java` | Có thể thay `StubQrValidator` bằng validator ECDSA thật, đổi `RabbitAttendancePublisher` sang publisher khác (ví dụ Site Edge Node), hoặc thêm quy tắc RBAC mới (`RbacRouteRule`) và chính sách `RbacPolicy` tùy chỉnh mà **không phải sửa** mã nguồn `AccessService`, `AttendanceSyncWorker` hay `AttendanceQueryController`. |
| **L — Liskov Substitution Principle (LSP)** | `contracts/.../IGateController.java` ← `TurnstileSimulator` & fake trong `AccessServiceTest`, `PendingTransactionRecoveryTest`<br>`contracts/.../IAttendanceStore.java` ← `SqliteAttendanceStore` & `InMemoryStore`/`FakeStore`<br>`contracts/.../IAuditWriter.java` ← `JdbcAuditWriter` & in-memory writer trong test | Mọi cài đặt đều tuân thủ đúng tiền/hậu điều kiện của hợp đồng: `TurnstileSimulator` idempotent theo `transactionId` và trả đúng tập `GateResult` (`OPENED`/`TIMEOUT`/`FAULT`), có thể thay bằng adapter turnstile phần cứng mà không đổi hành vi của `AccessService`. |
| **I — Interface Segregation Principle (ISP)** | `contracts/.../IAuditWriter.java` (chỉ có `write(AuditRecord)`)<br>`audit-lib/.../IAuditReader.java` (chỉ có `findRecent`, `findByActor`, `findByAction`)<br>5 interface nhỏ trong `contracts/` thay vì 1 god interface | Tách triệt để giao diện ghi kiểm toán (`IAuditWriter`) khỏi giao diện đọc (`IAuditReader`): service chỉ ghi log không bao giờ thấy hàm đọc/sửa/xóa; API tra cứu của `HR`/`ADMIN` (`AuditQueryController`) chỉ đọc qua `IAuditReader` và không tồn tại bất kỳ hàm `update`/`delete` nào ở mức compile-time. |
| **D — Dependency Inversion Principle (DIP)** | `kiosk-agent/.../AccessService.java` (nhận `IQrValidator`, `IGateController`, `IAttendanceStore`, `Clock`)<br>`kiosk-agent/.../AttendanceSyncWorker.java` (nhận `IAttendanceStore`, `IAttendancePublisher`, `Clock`)<br>`audit-lib/.../DefaultRbacAuthorizer.java` (nhận `RbacPolicy`, `IAuditWriter`, `Clock`)<br>`attendance-service/.../AuditQueryController.java` (nhận `IAuditReader`, `IAuditWriter`, `Clock`) | Các module nghiệp vụ cấp cao chỉ phụ thuộc vào abstraction (`contracts/` và `audit-lib` interfaces) được truyền qua constructor injection. Nhờ đó toàn bộ unit test trọng yếu (`AccessServiceTest`, `AttendanceSyncWorkerTest`, `PendingTransactionRecoveryTest`, `DefaultRbacAuthorizerTest`, `RbacHandlerInterceptorTest`) chạy thuần Java trong vài trăm mili-giây mà không cần khởi động Spring context, SQLite thật hay RabbitMQ. |

### 5.2.2. Kết quả tự rà soát SOLID qua PR Review và định hướng cải tiến

Trong quá trình review mã nguồn các nhánh (`main`, `origin/nam`, `origin/dung`, `origin/vu`), nhóm ghi nhận một số điểm cần khắc phục hoặc đánh đổi có kiểm soát:

1. **`KioskController` (`kiosk-agent`, SRP & DIP):** Đang vừa xử lý `/api/scan` vừa điều khiển `/api/simulator/mode` và inject trực tiếp lớp cụ thể `TurnstileSimulator`. Đề xuất tách `SimulatorController` riêng kích hoạt theo bean/profile giả lập để khi chuyển sang phần cứng thật không gây lỗi Spring.
2. **`QrCodeDecoderController` (`origin/nam`, SRP & DIP):** Logic xử lý ảnh (`ImageIO`) và giải mã ZXing nằm trực tiếp trong controller. Đề xuất tách ra interface `IQrImageDecoder` / `ZxingQrImageDecoder`.
3. **`AttendanceEventListener` & `AttendanceQueryController` (`attendance-service`, DIP):** Inject trực tiếp lớp cụ thể `AttendanceRecordRepository` thay vì interface repository (khiến test phải mock lớp cụ thể); tương tự `SyncStatusController` (`origin/dung`) inject trực tiếp `AttendanceSyncWorker`.
4. **`AttendanceSyncWorker` (`origin/dung`, SRP & thread-safety):** Gộp điều phối sync, tính exponential backoff và giữ trạng thái metrics/HTTP (`consecutiveFailures`, `nextRetryAt` nên bổ sung `volatile`/atomic khi đọc từ HTTP thread).
5. **`IAttendanceStore` & `IGateController` (đánh đổi ISP ở M2):** `IAttendanceStore` gộp 3 nhóm thao tác của 3 client (`AccessService`, `PendingTransactionRecovery`, `AttendanceSyncWorker`) và `IGateController` trên `origin/nam` bổ sung `default getStatus(transactionId)` phục vụ ADR-10. Nhóm ghi nhận đây là đánh đổi có chủ đích để giảm số lượng file ở M2, có thể tách thành `IGateStatusReader` / `ISyncQueueStore` khi hệ thống mở rộng.
6. **`LoadTestMain` (`origin/vu`, SRP & OCP):** Gom phân tích tham số CLI, chọn kiểu sinh token (`if (signingKey != null)`), gọi HTTP song song và tính `p95` trong 1 lớp tĩnh; đề xuất tách chiến lược sinh token (`TokenSupplier`) và kiểm tra trường `gateOpened` trong JSON trả về.

---

## 5.3. Thiết kế kiểm toán bất biến (`audit-lib`) và RBAC tối thiểu

### 5.3.1. Nhật ký kiểm toán chỉ ghi thêm (Append-Only Audit Log)

Tính toàn vẹn của nhật ký kiểm toán được bảo vệ theo mô hình **phòng thủ nhiều lớp (defense-in-depth)** ở cả 3 tầng:

1. **Tầng hợp đồng & mã nguồn (`contracts/` + `audit-lib/`):**
   - `IAuditWriter` chỉ định nghĩa duy nhất `void write(AuditRecord record)`; `JdbcAuditWriter` chỉ thực thi câu lệnh `INSERT INTO audit_log (...)` sau khi kiểm tra hợp lệ đầu vào (`occurredAt`, `actor`, `action`).
   - `IAuditReader` / `JdbcAuditReader` chỉ thực thi câu lệnh `SELECT` có giới hạn `LIMIT` (tối đa 500 bản ghi/lần truy vấn).
   - `AuditQueryController` (`/api/audit`) chỉ phơi bày HTTP `GET`, đồng thời tự ghi nhận lại sự kiện `AUDIT_LOG_QUERIED` mỗi khi có người tra cứu nhật ký.
2. **Tầng phân quyền cơ sở dữ liệu PostgreSQL (`infra/postgres-init/01-audit-rbac.sql`):**
   - Thu hồi toàn bộ quyền trên `audit_log` khỏi `PUBLIC`.
   - Tạo hai DB role đặc quyền tối thiểu:
     - `audit_writer`: **chỉ** có quyền `INSERT` trên `audit_log` và `USAGE, SELECT` trên sequence `audit_log_id_seq` (không có `SELECT`, `UPDATE`, `DELETE`, `TRUNCATE`).
     - `audit_reader`: **chỉ** có quyền `SELECT` trên `audit_log` (không có `INSERT`, `UPDATE`, `DELETE`, `TRUNCATE`).
   - Trong `infra/docker-compose.yml`, `attendance-service` cấu hình pool kết nối riêng biệt `AUDIT_WRITER_USERNAME=audit_writer` cho `JdbcAuditWriter` và `AUDIT_READER_USERNAME=audit_reader` cho `JdbcAuditReader`.
3. **Tầng ràng buộc bất biến trong DB (`trg_audit_log_immutable`):**
   - Trigger `BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_log` gọi hàm `prevent_audit_log_mutation()` ném ngoại lệ PostgreSQL, ngăn chặn sửa/xóa bảng `audit_log` ngay cả khi truy cập bằng tài khoản quản trị `tmc`.

### 5.3.2. Ma trận phân quyền RBAC tối thiểu

RBAC tối thiểu được cài đặt trong `com.tmc.attendance.audit.rbac` với 5 vai trò (`Role`) và 8 quyền (`Permission`) theo nguyên tắc đặc quyền tối thiểu (*Least Privilege*):

| Vai trò (`Role`) | `ATTENDANCE_READ_SELF` | `ATTENDANCE_READ_ALL` | `ATTENDANCE_REVIEW_FLAGGED` | `DEVICE_REGISTER` | `DEVICE_REVOKE` | `KIOSK_SCAN` | `SIMULATOR_CONTROL` | `AUDIT_READ` |
|---|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| `EMPLOYEE` | Có (chỉ bản thân) | — | — | Có | — | — | — | — |
| `GUARD` | Có | Có | Có | — | — | Có | — | — |
| `HR` | Có | Có | Có | Có | Có | — | — | Có |
| `ADMIN` | Có | Có | Có | Có | Có | Có | Có | Có |
| `KIOSK_AGENT` | — | — | — | — | — | Có | — | — |

**Cơ chế thực thi trên HTTP (`RbacHandlerInterceptor`, chế độ *fail-closed*):**
- Ánh xạ endpoint → quyền qua danh sách `RbacRouteRule` cấu hình tại `AuditRbacConfig` của `attendance-service`:
  - `GET /api/audit`, `GET /api/audit/**` → `AUDIT_READ` (`HR`, `ADMIN`)
  - `GET /api/attendance/flagged`, `GET /api/attendance/pending-verification` → `ATTENDANCE_REVIEW_FLAGGED` (`GUARD`, `HR`, `ADMIN`)
  - `GET /api/attendance/count` → `ATTENDANCE_READ_ALL` (`GUARD`, `HR`, `ADMIN`)
  - `GET /api/attendance?employeeId=...` → `ATTENDANCE_READ_SELF` (nếu là `EMPLOYEE`, interceptor buộc `employeeId == X-Actor-Id` để chặn xem trộm chấm công đồng nghiệp).
- Mọi yêu cầu thiếu/sai header `X-Actor-Id`, `X-Actor-Role` trả về **HTTP 401** và tự động ghi sự kiện `RBAC_UNAUTHENTICATED` vào `audit_log`.
- Mọi yêu cầu vượt quyền trả về **HTTP 403** và tự động ghi sự kiện `RBAC_DENIED` vào `audit_log`.

---

## 5.4. Tóm tắt các quyết định kiến trúc bổ sung (ADR-08 đến ADR-10)

| Mã ADR | Tài liệu | Mối quan hệ với M1 | Tóm tắt quyết định & phạm vi M2 |
|---|---|---|---|
| **ADR-08** | `docs/adr/ADR-08-qr-gan-thiet-bi.md` | Supersedes một phần ADR-03 | QR gắn cặp khóa ECDSA P-256 trên thiết bị, sinh offline chu kỳ 15 giây; kiosk lưu khóa công khai để xác thực tại chỗ không phụ thuộc WAN. |
| **ADR-09** | `docs/adr/ADR-09-site-edge-node.md` | Bổ sung ADR-02, ADR-04 | Đề xuất Site Edge Node mỗi nhà máy chia sẻ `nonce`/anti-passback qua LAN (chỉ thiết kế ở M2; M2 dùng cơ chế hậu kiểm gắn cờ `DUPLICATE_QR_NONCE`). |
| **ADR-10** | `docs/adr/ADR-10-xu-ly-ket-qua-turnstile-chua-xac-dinh.md` | Bổ sung ADR-04, ADR-05 | Write-before-open + `transactionId` idempotent + trạng thái `PENDING_VERIFICATION` và `PendingTransactionRecovery` hỏi lại turnstile trước khi đẩy bảo vệ/HR đối soát. |
