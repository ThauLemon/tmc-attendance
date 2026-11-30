# Load test

Đo độ trễ p95 của luồng quét bằng Java và gọi đồng thời `/api/scan`.

## Chạy

Từ root repo:

```bash
mvn -pl load-test -am exec:java -Dexec.args="http://localhost:8082 800 40"
```

Tham số: `<kiosk-url> <tổng-lượt> <độ-đồng-thời>`. Mặc định là `http://localhost:8082`, `800`, `40`.

## Interface và phụ thuộc

- Entry point: `com.tmc.attendance.loadtest.LoadTestMain`; `run(url, total, concurrency)` trả về số lượt thành công/thất bại và p95 trong `RunResult`.
- Gửi HTTP POST tới endpoint `/api/scan` của kiosk, không cần thêm thư viện HTTP ngoài JDK.
- Phụ thuộc module `contracts` để dùng `QrTokenSigner` khi cấu hình khóa ký. Mặc định dùng token skeleton `EMP:<mã nhân viên>`.
- Cần JDK 21, Maven 3.9 và kiosk đang chạy để thực hiện tải thật.

Trong skeleton hiện tại, token mặc định dùng dạng `EMP:<mã nhân viên>`.
Khi Hưng hoàn tất validator thật, đặt hai biến môi trường để load test ký token ngay trước mỗi request:

- `LOAD_TEST_PRIVATE_KEY_PEM`: đường dẫn file khóa EC P-256 PKCS8 (PEM).
- `LOAD_TEST_DEVICE_ID`: mã thiết bị load test.

```bash
LOAD_TEST_PRIVATE_KEY_PEM=/path/device-private.pem LOAD_TEST_DEVICE_ID=load-device \
  mvn -pl load-test -am exec:java -Dexec.args="http://localhost:8082 800 40"
```

## Quy ước test

- Unit test đặt trong `src/test/java`, dùng JUnit 5 và tên lớp kết thúc bằng `Test`.
- Test không gọi dịch vụ ngoài; đo phần tính toán cục bộ bằng hàm thuần.
- Validation trọng yếu chạy bằng `mvn verify`; CI phải xanh trước khi merge.
