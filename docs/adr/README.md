# Architecture Decision Records

Mã ADR trong code phải trùng với report.

| Mã | Quyết định | Quan hệ với M1 | Trạng thái |
|---|---|---|---|
| ADR-01 đến ADR-07 | Xem report M1, Mục 4.3 | | Đã có |
| [ADR-08](ADR-08-qr-gan-thiet-bi.md) | QR gắn thiết bị, sinh offline, chu kỳ 15 giây; kiosk giữ danh sách khóa thiết bị | Thay thế một phần ADR-03 | Đã cài đặt |
| [ADR-09](ADR-09-site-edge-node.md) | Site Edge Node mỗi nhà máy | Bổ sung ADR-02, ADR-04 | Chỉ thiết kế |
| [ADR-10](ADR-10-turnstile-chua-xac-dinh.md) | Xử lý kết quả turnstile chưa xác định | Bổ sung ADR-04, ADR-05 | Đã cài đặt |

Mỗi ADR gồm: Bối cảnh, Quyết định, Hệ quả, Phương án đã cân nhắc, và nơi cài đặt trong code.
Việc ADR mới thay thế ADR cũ là cách làm chuẩn, report cần nói rõ điều này.
