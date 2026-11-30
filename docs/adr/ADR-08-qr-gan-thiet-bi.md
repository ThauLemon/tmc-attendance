# ADR-08: QR gắn thiết bị, sinh offline, chu kỳ 15 giây

- **Trạng thái:** Đã chấp nhận, đã cài đặt ở M2
- **Thay thế một phần:** ADR-03 (QR động 30 giây do trung tâm cấp)
- **Liên quan:** Issue 1 (mất kết nối), Issue 2 (lộ QR tĩnh), NFR-01, NFR-03

## Bối cảnh

ADR-03 của M1 cho trung tâm cấp QR sống 30 giây. Cách này còn hai lỗ hổng mà chính report M1 đã thừa nhận:

1. Điện thoại mất 4G thì không lấy được QR mới, nên nhân viên không vào được cổng. Đây là điểm đứt lớn nhất của Issue 1.
2. QR chỉ là chuỗi bí mật do server cấp. Ai chụp được màn hình trong 30 giây thì dùng được, và gửi ảnh QR qua email thì còn tệ hơn (Issue 2).

## Quyết định

1. **Đăng ký thiết bị (online, một lần).** Trình duyệt tạo cặp khóa ECDSA P-256 bằng WebCrypto với khóa riêng
   `extractable: false`, lưu trong IndexedDB. Khóa công khai (SPKI) gửi lên identity-service.
   Mỗi nhân viên chỉ có **một** thiết bị ACTIVE: đăng ký máy mới thì máy cũ bị thu hồi.
2. **Sinh QR offline.** Cứ 15 giây, điện thoại ký token mới, không cần mạng:
   `v1.<deviceId>.<issuedAtEpochSeconds>.<nonce>.<chữ ký base64url>`.
   Chữ ký dạng P1363 (r‖s, 64 byte). Kiosk verify bằng `SHA256withECDSAinP1363Format` trên **đúng chuỗi byte đã ký**.
3. **Kiosk giữ danh sách khóa.** Kiosk tải danh sách khóa ACTIVE từ identity-service mỗi 30 giây (khoảng 1.400 khóa × 91 byte ≈ 130 KB),
   lưu xuống SQLite. Mỗi lượt quét chỉ còn một phép tra bảng và một phép verify, không gọi mạng.
4. **Chuỗi luật kiểm tại kiosk:** hạn dùng (15 giây + 3 giây lệch đồng hồ) → chữ ký thiết bị → anti-passback → nonce dùng một lần.
5. **Kiosk ngừng tự mở cổng** khi danh sách khóa cũ hơn `kiosk.qr.max-key-list-age` (mặc định 24 giờ). Thiết bị vừa bị thu hồi
   chỉ còn hiệu lực trên một kiosk mất đồng bộ tối đa khoảng thời gian này.
6. **Bỏ gửi ảnh QR tĩnh qua email.** Email chỉ chứa link tới trang employee-qr-web, phải đăng nhập.

## Hệ quả

- Điện thoại offline vẫn qua cổng được (Issue 1). Copy QR sang máy khác vô dụng vì máy đó không có khóa riêng để ký token mới (Issue 2).
- QR ngắn (~155 ký tự), quét bằng webcam ở mức sửa lỗi L được.
- Một cơ chế giải quyết cả hai Issue, thay vì hai cơ chế riêng.
- **Giới hạn:** cho mượn cả chiếc điện thoại thì kỹ thuật không chặn được. Giảm thiểu bằng bảo vệ tại cổng, phát hiện bất thường,
  và (thiết kế, chưa cài) yêu cầu PIN hoặc sinh trắc học trước khi hiện QR.
- WebCrypto chỉ chạy trên HTTPS hoặc localhost, nên khi demo trên điện thoại phải dùng tunnel hoặc mkcert.

## Phương án đã cân nhắc

| Phương án | Lý do không chọn |
|---|---|
| Giữ ADR-03 (QR do trung tâm cấp) | Điện thoại offline thì không vào được cổng |
| TOTP với bí mật chung (HMAC) | Kiosk phải giữ bí mật của mọi nhân viên; lộ một kiosk là lộ tất cả |
| Nhét chứng chỉ do trung tâm ký vào QR | QR dài gấp đôi và phải verify hai chữ ký; danh sách khóa 130 KB đẩy xuống kiosk đơn giản hơn |
| NFC/BLE | Cần phần cứng mới ở cổng, ngoài phạm vi |

## Cài đặt trong code

| Thành phần | File |
|---|---|
| Định dạng token, ký/verify Java | `contracts/src/main/java/com/tmc/attendance/contracts/QrToken.java`, `QrTokenSigner.java` |
| Sinh khóa, ký token trên điện thoại | `identity-service/src/main/resources/static/app.js`, `sw.js` |
| Đăng ký, thu hồi, danh sách khóa | `identity-service/src/main/java/com/tmc/attendance/identity/device/DeviceRegistrationService.java` |
| Đồng bộ khóa xuống kiosk | `kiosk-agent/src/main/java/com/tmc/attendance/kiosk/qr/DeviceKeySyncJob.java`, `SqliteDeviceKeyDirectory.java` |
| Validator và các luật | `kiosk-agent/src/main/java/com/tmc/attendance/kiosk/qr/SignedQrValidator.java`, `FreshnessRule.java`, `DeviceSignatureRule.java`, `AntiPassbackRule.java`, `NonceReplayRule.java` |
| Test | `kiosk-agent/src/test/java/com/tmc/attendance/kiosk/qr/SignedQrValidatorTest.java` |
