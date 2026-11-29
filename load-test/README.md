# Load test

Đo độ trễ p95 của luồng quét bằng Java và gọi đồng thời `/api/scan`.

## Chạy

Từ root repo:

```bash
mvn -pl load-test -am exec:java -Dexec.args="http://localhost:8082 800 40"
```

Tham số: `<kiosk-url> <tổng-lượt> <độ-đồng-thời>`. Mặc định là `http://localhost:8082`, `800`, `40`.

Trong skeleton hiện tại, token mặc định dùng dạng `EMP:<mã nhân viên>`.
Khi Hưng hoàn tất validator thật, đặt hai biến môi trường để load test ký token ngay trước mỗi request:

- `LOAD_TEST_PRIVATE_KEY_PEM`: đường dẫn file khóa EC P-256 PKCS8 (PEM).
- `LOAD_TEST_DEVICE_ID`: mã thiết bị load test.

```bash
LOAD_TEST_PRIVATE_KEY_PEM=/path/device-private.pem LOAD_TEST_DEVICE_ID=load-device \
  mvn -pl load-test -am exec:java -Dexec.args="http://localhost:8082 800 40"
```

## Quy ước test

- Unit test đặt cạnh module tại `src/test/java`, đặt tên `<Tên>.Test`? Logic nghiệp vụ có test JUnit 5.
- Test không gọi dịch vụ ngoài; đo phần tính toán cục bộ bằng hàm thuần.
- Validation trọng yếu chạy bằng `mvn verify`; CI phải xanh trước khi merge.
