# Kịch bản demo (quay video đính kèm report)

Mỗi bước chứng minh một yêu cầu. Lệnh viết cho PowerShell trên Windows; Linux/macOS dùng `infra/chaos.sh` tương ứng.

## 0. Khởi động

```powershell
docker compose -f infra/docker-compose.yml down -v
docker compose -f infra/docker-compose.yml up --build -d
```

Đợi khoảng 1 phút. Tài khoản demo (tạo tự động):

| Tài khoản | Mật khẩu | Vai trò |
|---|---|---|
| `E0001` … `E1400` | PIN `123456` | Nhân viên |
| `guard01` | `Tmc@2026` | Bảo vệ |
| `hr01` | `Tmc@2026` | Nhân sự |
| `admin` | `Tmc@2026` | Quản trị |
| `sup01`, `exec01` | `Tmc@2026` | Quản đốc, ban điều hành |

Lấy token quản trị để gọi API (dùng ở các bước sau):

```powershell
$hr = (Invoke-RestMethod -Method Post http://localhost:8081/api/auth/login -ContentType 'application/json' -Body '{"username":"hr01","password":"Tmc@2026"}').token
$guard = (Invoke-RestMethod -Method Post http://localhost:8081/api/auth/login -ContentType 'application/json' -Body '{"username":"guard01","password":"Tmc@2026"}').token
```

## 1. Quét QR, cổng mở, hiện độ trễ → NFR-01

1. Mở http://localhost:8081 (trên máy tính) hoặc qua HTTPS tunnel (trên điện thoại). Đăng nhập `E0001` / `123456`.
2. Đợi tối đa 30 giây để kiosk tải khóa (hoặc gọi `Invoke-RestMethod -Method Post http://localhost:8082/api/device-keys/refresh`).
3. Mở màn hình kiosk http://localhost:8082, bật camera và quét QR (hoặc mở mục "Token dạng chữ" rồi dán vào kiosk).
4. Màn hình kiosk hiện `CONFIRMED` và độ trễ (ms).

## 2. Ảnh chụp màn hình và QR dùng lặp → Issue 2

- Chụp màn hình QR, đợi 20 giây rồi quét ảnh → bị từ chối "QR đã hết hạn".
- Quét lại đúng token vừa dùng → "QR này đã được dùng".
- Cắt WAN (bước 3), quét **cùng một token** ở kiosk-1 (http://localhost:8082, IN) và kiosk-2 (http://localhost:8083, IN) trong 15 giây →
  cả hai đều qua (hai kiosk không biết nonce của nhau, đánh đổi ADR-09). Nối lại WAN rồi xem cờ:

```powershell
Invoke-RestMethod http://localhost:8084/api/attendance/flagged -Headers @{Authorization="Bearer $hr"}
```

## 3. Mất WAN 50 lượt → NFR-02, Issue 1

```powershell
Invoke-RestMethod http://localhost:8084/api/attendance/count           # ghi lại total trước
./infra/chaos.ps1 -Action wan-down
docker compose -f infra/docker-compose.yml --profile tools run --rm load-test --kiosk http://kiosk-1:8080 --identity http://identity-service:8080 --scans 50 --devices 25 --concurrency 10 --first-employee 501
Invoke-RestMethod http://localhost:8082/api/sync/status                # còn bản ghi tồn, đang backoff
./infra/chaos.ps1 -Action wan-up
Invoke-RestMethod http://localhost:8084/api/attendance/count           # sau tối đa ~60 giây: total tăng đúng 50
```

`total` phải tăng đúng 50: không mất, không trùng (idempotent theo `transactionId`).

## 4. Điện thoại offline → Issue 1

Sau khi đăng ký ở bước 1, bật chế độ máy bay trên điện thoại. Trang vẫn đổi QR mỗi 15 giây (dòng trạng thái báo "Đang offline"),
và vẫn quét qua cổng được.

## 5. Kill kiosk giữa giao dịch → phục hồi (ADR-10)

```powershell
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=TIMEOUT"
./infra/chaos.ps1 -Action kill-kiosk -Kiosk kiosk-1 -RecoverySeconds 10
docker compose -f infra/docker-compose.yml logs kiosk-1 | Select-String "Đối soát|Phục hồi"
```

## 6. Turnstile timeout → PENDING_VERIFICATION → bảo vệ kết luận (ADR-10)

```powershell
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=TIMEOUT"
# quét một QR ở kiosk-1 → màn hình hiện PENDING_VERIFICATION
Invoke-RestMethod http://localhost:8082/api/verification -Headers @{Authorization="Bearer $guard"}
Invoke-RestMethod -Method Post "http://localhost:8082/api/verification/<transactionId>/resolve?result=CONFIRMED" -Headers @{Authorization="Bearer $guard"}
Invoke-RestMethod http://localhost:8084/api/attendance/pending-verification -Headers @{Authorization="Bearer $hr"}   # bản ghi biến mất khỏi danh sách
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=OK"
```

## 7. RBAC và audit → NFR-03

```powershell
$emp = (Invoke-RestMethod -Method Post http://localhost:8081/api/auth/login -ContentType 'application/json' -Body '{"username":"E0002","password":"123456"}').token
Invoke-RestMethod "http://localhost:8084/api/attendance?employeeId=E0001" -Headers @{Authorization="Bearer $emp"}   # 403
$admin = (Invoke-RestMethod -Method Post http://localhost:8081/api/auth/login -ContentType 'application/json' -Body '{"username":"admin","password":"Tmc@2026"}').token
Invoke-RestMethod "http://localhost:8081/api/audit?limit=20" -Headers @{Authorization="Bearer $admin"}
```

## 8. Load test 800 lượt → p95

```powershell
docker compose -f infra/docker-compose.yml --profile tools run --rm load-test
```
