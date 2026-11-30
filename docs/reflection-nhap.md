# Reflection: SOLID đã giúp thiết kế TMC thế nào (BẢN NHÁP)

> Bản nháp dựa trên những gì thực sự xảy ra trong repo. Anh gom thêm ý kiến từng người code rồi viết lại bằng lời của nhóm trước khi đưa vào report.

## SOLID giúp gì

**Bảy người code song song nhờ contracts (DIP + ISP).** Nhóm chốt `contracts/` trước (`IQrValidator`, `IGateController`, `IAttendanceStore`,
`IAttendancePublisher`, `IAuditWriter`). Nam viết kiosk với `StubQrValidator` trong khi validator thật chưa có. Khi `SignedQrValidator`
xong, nhóm chỉ xóa lớp stub; `AccessService` và test của nó không đổi một dòng. Vũ viết load test với token dạng cũ, rồi chuyển sang
token ký thật mà không phải đợi ai.

**Test nhanh và không cần hạ tầng (DIP).** Phần lớn 53 unit test dùng cài đặt giả của interface (lambda, map trong bộ nhớ).
Test validator dùng khóa EC thật nhưng không cần SQLite hay Spring, chạy dưới 0,1 giây.

**Thêm luật mà không sửa lớp cũ (OCP).** Validator ban đầu dễ thành một hàm dài: parse, hạn dùng, chữ ký, nonce, anti-passback.
Tách thành chuỗi `QrValidationRule` giúp mỗi luật được test riêng. Thứ tự luật cũng thành quyết định thiết kế rõ ràng:
luật nonce chạy cuối để token bị anti-passback từ chối không "đốt" mất nonce (`rejectedTokenDoesNotBurnNonce`).

**LSP buộc nhóm viết rõ hợp đồng.** Để `TurnstileSimulator` thay được cho phần cứng thật, nhóm phải ghi rõ: `open` idempotent theo
`transactionId`, `getStatus` trả `TIMEOUT` khi chưa biết. Chính hợp đồng này làm ADR-10 (đối soát) khả thi.

**Đường mở cho Site Edge Node (ISP + DIP).** Vì nonce, trạng thái IN/OUT và nguồn khóa là ba interface riêng
(`INonceRegistry`, `IPresenceTracker`, `IDeviceKeySource`), ADR-09 chỉ là thay cài đặt, không phải viết lại kiosk.

## Khó khăn

- **Đổi contracts giữa chừng.** ADR-10 cần thêm `getStatus` và đồng bộ lại khi đổi trạng thái. Nhóm dùng `default` method để
  không phá cài đặt và test cũ, nhưng vẫn phải báo cả nhóm và ghi vào ADR.
- **Lỗi nằm ở chỗ nối giữa hai người.** Mỗi phần đúng khi đứng riêng, nhưng bản ghi `PENDING_VERIFICATION` đã đồng bộ rồi được đối soát
  thành `CONFIRMED` thì không bao giờ lên trung tâm. Lỗi này chỉ lộ ra khi tích hợp. Cách sửa vẫn theo SRP: kho cục bộ tự đánh dấu
  "chưa đồng bộ" khi trạng thái đổi; trung tâm chỉ cho chuyển một chiều.
- **Không lạm dụng interface.** Không phải lớp nào cũng cần interface: `PasswordHasher`, `DevicePublicKeys` là lớp cụ thể vì
  không có lý do thay thế. Interface chỉ đặt ở ranh giới có thật (lưu trữ, mạng, phần cứng).
- **Tích hợp muộn.** Skeleton trễ 6 ngày và nhánh để lâu không merge, nên rủi ro lớn nhất theo kế hoạch (tích hợp muộn) đã xảy ra đúng như dự đoán.

## Kết luận

SOLID không làm code ngắn đi, nhưng làm cho việc thay thế và kiểm thử rẻ đi. Nhờ vậy nhóm thay được stub bằng cài đặt thật, thêm đối soát
và chuẩn bị chỗ cho Site Edge Node mà không phải viết lại luồng chính.
