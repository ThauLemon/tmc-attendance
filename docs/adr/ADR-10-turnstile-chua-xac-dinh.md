# ADR-10: Xử lý kết quả turnstile chưa xác định

- **Trạng thái:** Đã chấp nhận, đã cài đặt ở M2
- **Bổ sung:** ADR-04 (store-and-forward), ADR-05 (write-before-open)
- **Liên quan:** Issue 1, NFR-02

## Bối cảnh

Kiosk ghi bản ghi `PENDING` xuống SQLite trước khi mở cổng (write-before-open). Có hai trường hợp không biết cổng đã mở hay chưa:

1. Turnstile không trả lời trong thời gian chờ (lỗi LAN kiosk ↔ turnstile).
2. Kiosk sập giữa giao dịch: lúc khởi động lại còn bản ghi `PENDING`.

M1 chỉ gắn `PENDING_VERIFICATION` rồi dừng, chưa có quy trình xác minh.

## Quyết định

1. **Trạng thái rõ ràng:** `PENDING` → `CONFIRMED` / `FAILED` / `PENDING_VERIFICATION`.
2. **Hỏi lại turnstile theo `transactionId`.** `IGateController` có thêm `getStatus(transactionId)`. Turnstile phải idempotent theo
   `transactionId`: gọi `open` lặp với cùng mã không mở cổng lần hai.
3. **Đối soát tự động** (`PendingTransactionRecovery`):
   - lúc khởi động: mọi bản ghi `PENDING` (kiosk vừa sập);
   - định kỳ 5 giây: `PENDING` cũ hơn 30 giây và mọi `PENDING_VERIFICATION`.
4. **Đối soát thủ công:** bảo vệ (quyền `RESOLVE_GATE_VERIFICATION`) xem danh sách và kết luận `CONFIRMED` hoặc `FAILED`
   qua `GET/POST /api/verification` trên kiosk. Mọi kết luận được ghi audit.
5. **Kết luận phải lên tới trung tâm.** Đổi trạng thái thì bản ghi được đánh dấu chưa đồng bộ lại. Sync worker chỉ đánh dấu đã đồng bộ
   nếu trạng thái chưa đổi trong lúc gửi. `attendance-service` chỉ cho phép `PENDING_VERIFICATION` → `CONFIRMED`/`FAILED`
   (idempotent, message gửi lặp không làm sai dữ liệu).

## Hệ quả

- Không mất bản ghi khi kiosk sập hay turnstile timeout (NFR-02): bản ghi luôn có trong SQLite trước khi cổng mở.
- Không tính công sai: lượt chưa xác định không được coi là `CONFIRMED` cho tới khi turnstile hoặc bảo vệ xác nhận.
- HR thấy danh sách chờ xác minh tại `GET /api/attendance/pending-verification` (quyền `VIEW_ANOMALIES`).
- `contracts/IAttendanceStore` có thêm phương thức `default markSynced(AttendanceEvent)`; cài đặt cũ vẫn chạy (đổi contracts đã báo nhóm).

## Phương án đã cân nhắc

| Phương án | Lý do không chọn |
|---|---|
| Coi timeout là đã mở | Có thể tính công cho người chưa vào |
| Coi timeout là chưa mở rồi mở lại | Có thể mở cổng hai lần cho một lượt |
| Chặn kiosk tới khi turnstile trả lời | Dồn hàng lúc đổi ca, phá NFR-01 |

## Cài đặt trong code

| Thành phần | File |
|---|---|
| Truy vấn trạng thái turnstile | `contracts/.../IGateController.java`, `kiosk-agent/.../TurnstileSimulator.java` |
| Đối soát tự động | `kiosk-agent/.../PendingTransactionRecovery.java` |
| Đối soát của bảo vệ | `kiosk-agent/.../VerificationController.java` |
| Đồng bộ lại khi đổi trạng thái | `kiosk-agent/.../SqliteAttendanceStore.java`, `AttendanceSyncWorker.java` |
| Áp kết luận ở trung tâm | `attendance-service/.../AttendanceRecordRepository.java` (`resolvePendingVerification`) |
| Test | `PendingTransactionRecoveryTest`, `TurnstileSimulatorTest`, `SqliteAttendanceStoreTest`, `AttendanceEventListenerTest` |
