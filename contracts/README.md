# contracts

Interface, DTO và định dạng dùng chung. Mọi service phụ thuộc module này, và module này không phụ thuộc gì (trừ JDK).
Đổi file ở đây phải báo cả nhóm và cập nhật ADR liên quan.

| File | Nội dung |
|---|---|
| `QrToken`, `QrTokenSigner` | Định dạng `v1.<deviceId>.<issuedAt>.<nonce>.<chữ ký>`, ký/verify ECDSA P-256 dạng P1363 (ADR-08) |
| `IQrValidator`, `ValidationResult` | Kiểm QR tại kiosk |
| `IGateController`, `GateResult` | Điều khiển turnstile; `getStatus` cho đối soát (ADR-10) |
| `IAttendanceStore`, `IAttendancePublisher` | Kho cục bộ và gửi lên trung tâm (ADR-04) |
| `AttendanceEvent`, `AttendanceStatus`, `Direction` | Bản ghi ra vào, cũng là nội dung message |
| `AttendanceMessaging` | Tên exchange, queue, DLQ |
| `DeviceKey` | Khóa công khai thiết bị đẩy xuống kiosk |
| `IAuditWriter`, `AuditRecord` | Nhật ký kiểm toán chỉ ghi thêm |

Thay đổi ở M2 (đều là `default` method nên không phá cài đặt cũ):
- `IGateController.getStatus(transactionId)`: ADR-10.
- `IAttendanceStore.markSynced(AttendanceEvent)`: chỉ đánh dấu đã đồng bộ nếu trạng thái chưa đổi trong lúc gửi (ADR-10).

```bash
mvn -pl contracts verify
```
