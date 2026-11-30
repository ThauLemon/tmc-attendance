# ADR-10: Xử lý kết quả turnstile chưa xác định

- **Trạng thái:** Accepted
- **Ngày:** 2026-11-30
- **Phụ trách:** Nguyễn Hoàng Anh
- **Quan hệ ADR:** Bổ sung ADR-04 (độ bền dữ liệu / idempotency) và ADR-05 (xử lý lỗi & vận hành cổng)

## 1. Bối cảnh

Trong luồng chấm công tại kiosk (`AccessService`), hệ thống áp dụng nguyên tắc *write-before-open* (ADR-04): ghi bản ghi ở trạng thái `PENDING` xuống SQLite cục bộ trước khi gửi lệnh mở thanh chắn tới turnstile qua LAN (`IGateController.open(transactionId, direction)`).

Tuy nhiên trong vận hành thực tế xảy ra hai tình huống khiến kiosk **không chắc chắn** cổng đã mở hay chưa:
1. **Turnstile timeout (`GateResult.TIMEOUT`):** Lệnh mở đã gửi đi nhưng mất gói tin phản hồi hoặc bộ điều khiển phản hồi quá thời hạn chờ.
2. **Kiosk sập giữa chừng:** Tiến trình `kiosk-agent` bị dừng đột ngột (`kill -9`, mất điện) ngay sau khi ghi `PENDING` xuống SQLite nhưng trước khi cập nhật trạng thái kết quả mở cổng.

Nếu kiosk tự động gửi lại lệnh mở không có idempotency sẽ khiến thanh chắn mở hai lần (rủi ro an ninh cho người đi theo sau); nếu tự ý đánh dấu `CONFIRMED` sẽ gây chấm công khống; nếu tự ý đánh dấu `FAILED` sẽ làm mất công của nhân viên đã đi qua cổng.

## 2. Quyết định

1. **Dùng `transactionId` (UUID) làm khóa khử trùng lặp đầu-cuối:**
   - Mỗi lượt quét hợp lệ tạo một `transactionId` duy nhất trước khi ghi SQLite và truyền xuống `IGateController.open(transactionId, direction)`.
   - Mọi cài đặt `IGateController` (từ `TurnstileSimulator` tới adapter phần cứng thật — LSP) phải đảm bảo `open(transactionId, direction)` có tính **idempotent** theo `transactionId` và hỗ trợ truy vấn lại trạng thái giao dịch qua `getStatus(transactionId)`.
2. **Định nghĩa trạng thái `PENDING_VERIFICATION` trong `contracts/AttendanceStatus`:**
   - Khi `IGateController.open(...)` trả `GateResult.OPENED` → cập nhật `CONFIRMED`.
   - Khi trả `GateResult.FAULT` → cập nhật `FAILED`.
   - Khi trả `GateResult.TIMEOUT` → cập nhật `PENDING_VERIFICATION` (không tự ý mở lại cổng).
3. **Cơ chế tự động phục hồi và đối soát (`PendingTransactionRecovery`):**
   - Khi `kiosk-agent` khởi động lại (`ApplicationRunner`) và định kỳ theo lịch nền, `PendingTransactionRecovery` quét các bản ghi còn `PENDING` hoặc `PENDING_VERIFICATION` trong SQLite và gọi `IGateController.getStatus(transactionId)`:
     - Nếu turnstile xác nhận `OPENED` → chuyển `CONFIRMED`.
     - Nếu turnstile báo `FAULT` → chuyển `FAILED`.
     - Nếu vẫn `TIMEOUT` (chưa xác định) → chuyển/giữ `PENDING_VERIFICATION` để tiếp tục đối soát.
4. **Đồng bộ lên trung tâm và quy trình hậu kiểm có phân quyền & kiểm toán:**
   - `AttendanceSyncWorker` đồng bộ tất cả bản ghi đã thoát khỏi `PENDING` (bao gồm `CONFIRMED`, `FAILED`, `PENDING_VERIFICATION`) lên `attendance-service` với khóa khử trùng lặp `transaction_id` (`ON CONFLICT (transaction_id) DO NOTHING`).
   - Bảo vệ (`GUARD`) và nhân sự (`HR`) tra cứu các ca `PENDING_VERIFICATION` qua `GET /api/attendance/pending-verification` (được bảo vệ bởi RBAC quyền `ATTENDANCE_REVIEW_FLAGGED`) để đối chiếu camera/sổ trực; mọi hành vi truy cập và xử lý đều được ghi nhận vào bảng bất biến `audit_log` qua `IAuditWriter`.

## 3. Hệ quả

### Tích cực
- **Không thất thoát giao dịch:** Mọi lượt quét hợp lệ đều có dấu vết trong SQLite ngay cả khi kiosk bị kill đột ngột hoặc turnstile timeout.
- **Không mở cổng lặp:** Nhờ idempotency theo `transactionId` và không retry mù lệnh mở cổng.
- **Minh bạch tính công và an ninh:** Tách bạch rõ giao dịch chắc chắn (`CONFIRMED`/`FAILED`) với giao dịch cần con người xác nhận (`PENDING_VERIFICATION`).

### Đánh đổi và biện pháp giảm thiểu
- **Phát sinh thao tác đối soát thủ công** đối với các ca turnstile không thể phản hồi lại trạng thái sau nhiều lần kiểm tra → giảm thiểu bằng vòng đối soát tự động định kỳ trước khi đẩy lên danh sách chờ xác minh.
- **Yêu cầu bộ điều khiển/adapter turnstile lưu lịch sử ngắn hạn theo `transactionId`:** Với phần cứng cũ không lưu được `transactionId`, `IGateController.getStatus` mặc định trả `GateResult.TIMEOUT` (an toàn, rơi về `PENDING_VERIFICATION` cho bảo vệ xác minh thủ công thay vì đoán sai).

## 4. Phương án đã cân nhắc

| Phương án | Ưu điểm | Nhược điểm | Kết luận |
|---|---|---|---|
| **1. Retry lệnh `open()` tự động khi timeout** | Xử lý nhanh nếu gói lệnh đầu bị rơi | Nếu lệnh đầu đã mở cổng sẽ gây mở lần 2 (lọt người đi theo) | Loại |
| **2. Đánh dấu `FAILED` ngay khi timeout và bảo nhân viên quét lại** | Không cần trạng thái trung gian | Nhân viên đã đi qua cổng sẽ bị mất công hoặc vướng anti-passback | Loại |
| **3. Write-before-open + `PENDING_VERIFICATION` + `PendingTransactionRecovery` hỏi theo `transactionId`** | An toàn cả an ninh lẫn dữ liệu chấm công, khôi phục tự động khi có phản hồi lại | Cần thêm trạng thái và giao diện tra cứu cho bảo vệ/HR | **Chọn** |

## 5. Liên kết mã nguồn và kiểm chứng

- `contracts/`: `AttendanceStatus.PENDING_VERIFICATION`, `GateResult.TIMEOUT`, `IGateController` (`open`, `getStatus`).
- `kiosk-agent/`: `AccessService`, `PendingTransactionRecovery`, `TurnstileSimulator` (hỗ trợ chuyển mode `TIMEOUT` qua `POST /api/simulator/mode?value=TIMEOUT`), `AccessServiceTest`, `PendingTransactionRecoveryTest`, `TurnstileSimulatorTest`.
- `infra/`: kịch bản chaos `kill-kiosk` (`infra/chaos.ps1`, `infra/chaos.sh`) kiểm chứng phục hồi sau khi kill tiến trình kiosk.
- `audit-lib/` & `attendance-service/`: phân quyền `Permission.ATTENDANCE_REVIEW_FLAGGED` cho endpoint `/api/attendance/pending-verification` và ghi nhật ký kiểm toán qua `IAuditWriter`.
