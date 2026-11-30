# Load test

Đo độ trễ p95 của luồng quét (NFR-01: kiosk ≤ 2 giây lúc cao điểm, ~800 lượt mỗi nhà máy).

## Cách chạy

**Không cần cài Java** (hệ thống đang chạy bằng docker-compose):

```bash
docker compose -f infra/docker-compose.yml --profile tools run --rm load-test
```

**Có JDK 21 + Maven:**

```bash
mvn -pl load-test -am package -DskipTests
java -jar load-test/target/load-test-0.1.0-SNAPSHOT.jar --kiosk http://localhost:8082 --identity http://localhost:8081 --out ket-qua.md
```

| Tham số | Mặc định | Ý nghĩa |
|---|---|---|
| `--kiosk` | `http://localhost:8082` | Kiosk cần đo |
| `--identity` | `http://localhost:8081` | identity-service để đăng ký thiết bị |
| `--scans` | 800 | Tổng số lượt quét |
| `--devices` | 200 | Số điện thoại giả lập (nhân viên `E0001`…) |
| `--concurrency` | 40 | Số luồng gửi đồng thời |
| `--first-employee` | 1 | Bắt đầu từ nhân viên số mấy (tránh trùng với lần chạy khác) |
| `--pin` | `123456` | PIN demo |
| `--out` | | Ghi bảng kết quả Markdown ra file |

Vẫn nhận cú pháp cũ: `<kiosk-url> <tổng-lượt> <độ-đồng-thời>`.

## Cách hoạt động

1. **Chuẩn bị:** mỗi điện thoại giả lập đăng nhập, tạo cặp khóa EC P-256 và đăng ký thiết bị giống hệt employee-qr-web,
   rồi yêu cầu kiosk tải lại danh sách khóa.
2. **Đo:** mỗi thiết bị quét tuần tự IN, OUT, IN… để không vướng anti-passback; mỗi lượt ký token **ngay trước khi gửi** bằng
   `QrTokenSigner` (token chỉ sống 15 giây). Các thiết bị chạy song song.
3. **Kết quả:** chỉ lượt `CONFIRMED` tính là thành công; lượt bị từ chối được thống kê theo lý do. In p50, p95, p99, max và kết luận NFR-01.

Kết quả đã đo: xem [docs/ket-qua-kiem-thu.md](../docs/ket-qua-kiem-thu.md).

## Quy ước test

- Unit test đặt trong `src/test/java`, dùng JUnit 5, tên lớp kết thúc bằng `Test`.
- Test không gọi dịch vụ ngoài; logic thuần (percentile, chia lượt, đếm kết quả) được test riêng.
- `mvn verify` phải xanh trước khi merge.
