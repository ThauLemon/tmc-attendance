# ADR-08: QR gắn thiết bị, sinh offline theo chu kỳ 15 giây

- **Trạng thái:** Accepted
- **Ngày:** 2026-11-30
- **Phụ trách:** Nguyễn Hoàng Anh
- **Quan hệ ADR:** Supersedes một phần ADR-03 (cơ chế cấp phát mã QR động ở M1)

## 1. Bối cảnh

Ở M1 (ADR-03), mã QR động giúp hạn chế gian lận chụp ảnh màn hình nhưng yêu cầu thiết bị nhân viên hoặc kiosk phụ thuộc vào kết nối mạng tới máy chủ trung tâm để xin/xác thực token. Tại các nhà máy của TMC, lưu lượng ra vào giờ cao điểm lớn (mục tiêu tải 800 lượt/đợt, độ trễ quét p95 thấp) trong khi kết nối WAN giữa nhà máy và trung tâm hoặc mạng di động tại khu vực cổng có thể chập chờn hoặc gián đoạn hoàn toàn.

Đồng thời, hệ thống cần bảo đảm không thể chấm công hộ bằng cách gửi ảnh chụp màn hình mã QR qua ứng dụng nhắn tin, và nếu một kiosk tại cổng bị xâm nhập vật lý thì kẻ tấn công vẫn không lấy được bí mật để giả mạo mã QR của nhân viên khác.

## 2. Quyết định

1. **Gắn danh tính với khóa bất đối xứng trên thiết bị (ECDSA P-256 / `secp256r1`):**
   - Mỗi thiết bị nhân viên sinh cặp khóa ECDSA P-256 cục bộ bằng WebCrypto trên `employee-qr-web` (phục vụ bởi `identity-service`). Khóa riêng (*private key*) không rời khỏi thiết bị; khóa công khai (*public key* dạng SPKI Base64) được đăng ký và lưu kèm trạng thái thu hồi trong `DeviceKey` (`deviceId`, `employeeId`, `publicKeySpkiBase64`, `revoked`).
2. **Định dạng QR token sinh hoàn toàn offline, chu kỳ 15 giây:**
   - Định dạng chuẩn chốt trong `contracts/QrToken`:
     ```text
     v1.<deviceId>.<issuedAtEpochSeconds>.<nonce>.<signatureBase64Url>
     ```
   - Thuật toán ký: `SHA256withECDSAinP1363Format` (64 byte `r||s`, khớp trực tiếp đầu ra WebCrypto) trên chuỗi UTF-8 `signedPayload()` (`v1.<deviceId>.<issuedAtEpochSeconds>.<nonce>`).
   - Mỗi 15 giây thiết bị tự sinh `nonce` ngẫu nhiên mới (`QrTokenSigner.randomNonce()`) và ký lại mà không cần gọi server.
3. **Kiosk giữ bản sao cục bộ danh sách khóa thiết bị và xác thực tại chỗ:**
   - Kiosk định kỳ đồng bộ danh sách khóa thiết bị hợp lệ từ `identity-service` (`GET /api/device-keys`) và lưu cục bộ.
   - Khi quét, `IQrValidator` tại `kiosk-agent` xác thực hoàn toàn offline theo 4 bước: (i) kiểm tra định dạng & chữ ký bằng `QrTokenSigner.verify(...)` với khóa công khai tương ứng `deviceId` (và `revoked == false`), (ii) kiểm tra TTL 15 giây cộng ngưỡng sai số đồng hồ (*clock skew*), (iii) kiểm tra `nonce` dùng một lần trong bộ nhớ/lưu trữ kiosk, (iv) kiểm tra luật *anti-passback*.
4. **Kiểm toán vòng đời thiết bị:**
   - Các thao tác nhạy cảm như đăng ký/thu hồi thiết bị phải đi qua RBAC tối thiểu (`DEVICE_REGISTER`, `DEVICE_REVOKE`) và ghi nhật ký bất biến qua `IAuditWriter`.

## 3. Hệ quả

### Tích cực
- **Khả dụng cao khi mất WAN và mất mạng di động:** Cả điện thoại lẫn kiosk đều hoạt động offline, không nghẽn cổ chai ở `identity-service` vào giờ cao điểm.
- **Chống chấm công hộ hiệu quả:** Ảnh chụp màn hình QR hết hạn sau 15 giây và bị chặn bởi `nonce` dùng một lần.
- **Giảm vùng ảnh hưởng khi lộ kiosk:** Kiosk chỉ lưu khóa công khai (`DeviceKey.publicKeySpkiBase64`), nên lộ dữ liệu kiosk không thể tạo chữ ký giả.

### Đánh đổi và biện pháp giảm thiểu
- **Phụ thuộc đồng bộ thời gian giữa điện thoại và kiosk:** Cần cấu hình NTP trên kiosk và chấp nhận khoảng dung sai nhỏ (ví dụ ±5 giây) xung quanh TTL 15 giây.
- **Độ trễ thu hồi thiết bị khi mất WAN:** Nếu nhân viên mất điện thoại đúng lúc nhà máy mất WAN, kiosk vẫn giữ cache cũ cho đến khi có mạng lại → giảm thiểu bằng đồng bộ định kỳ ngắn khi online và hậu kiểm tập trung tại `attendance-service`.
- **Dùng cùng mã QR ở 2 kiosk khác nhau trong 15 giây khi mất WAN:** Mỗi kiosk chỉ biết `nonce` của riêng mình → được xử lý ở cấp thiết kế bởi [ADR-09](ADR-09-site-edge-node.md) và cơ chế gắn cờ hậu kiểm `DUPLICATE_QR_NONCE` ở `attendance-service`.

## 4. Phương án đã cân nhắc

| Phương án | Ưu điểm | Nhược điểm | Kết luận |
|---|---|---|---|
| **1. QR động xin trực tiếp từ server (ADR-03 cũ)** | Thu hồi tức thời, chống lặp toàn cục dễ dàng | Chết hoàn toàn khi mất WAN hoặc mạng di động tại cổng; tải cao giờ cao điểm | Loại |
| **2. TOTP / HMAC khóa đối xứng chia sẻ với kiosk** | Sinh và kiểm offline rất nhanh | Lộ 1 kiosk làm lộ toàn bộ khóa bí mật của nhân viên → có thể giả mạo QR hàng loạt | Loại |
| **3. ECDSA P-256 gắn thiết bị + danh sách khóa công khai tại kiosk** | Offline 100%, không chia sẻ khóa bí mật cho kiosk, chuẩn hóa với WebCrypto | Phải quản lý vòng đời thiết bị, cần đồng bộ đồng hồ và cơ chế chống quét lặp liên-kiosk | **Chọn** |

## 5. Liên kết mã nguồn

- `contracts/`: `QrToken`, `QrTokenSigner`, `DeviceKey`, `IQrValidator`, `ValidationResult`, `QrTokenSignerTest`.
- `identity-service/`: `DeviceKeyController` (`/api/device-keys`), `employee-qr-web`.
- `kiosk-agent/`: `AccessService`, `IQrValidator` (hiện đang có `StubQrValidator`, sẽ thay bằng implementation thật theo DIP/OCP).
