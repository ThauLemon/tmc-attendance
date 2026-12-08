# Kịch bản demo (quay video đính kèm report)

Mỗi bước chứng minh một yêu cầu. Lệnh viết cho PowerShell trên Windows; Linux/macOS dùng `infra/chaos.sh` tương ứng.
Lần đầu chạy demo thì đọc [huong-dan-chay-demo.md](huong-dan-chay-demo.md): bản chi tiết, có hàm tiện ích, kết quả mong đợi và xử lý sự cố.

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
docker compose -f infra/docker-compose.yml --profile tools run --rm --no-deps load-test --kiosk http://kiosk-1:8080 --identity http://identity-service:8080 --scans 50 --devices 25 --concurrency 10 --first-employee 501
Invoke-RestMethod http://localhost:8082/api/sync/status                # đợi vài giây: pendingCount = 50, đang backoff
./infra/chaos.ps1 -Action wan-up
Invoke-RestMethod http://localhost:8084/api/attendance/count           # sau tối đa ~60 giây: total tăng đúng 50
```

`total` phải tăng đúng 50: không mất, không trùng (idempotent theo `transactionId`).

> **Bắt buộc có `--no-deps`.** Thiếu cờ này, `docker compose run` khởi động lại RabbitMQ và gắn nó lại vào mạng,
> tức là tự nối lại WAN giữa bài test: kiosk đẩy được dữ liệu ngay và bài demo mất ý nghĩa.
> `pendingCount` là số bản ghi tồn đo ở lượt đồng bộ gần nhất, nên ngay sau load test có thể vẫn hiện số cũ.

## 4. Điện thoại offline → Issue 1

Sau khi đăng ký ở bước 1, bật chế độ máy bay trên điện thoại. Trang vẫn đổi QR mỗi 15 giây (dòng trạng thái báo "Đang offline"),
và vẫn quét qua cổng được.

## 5. Kill kiosk giữa giao dịch → phục hồi (ADR-10)

Ở chế độ `TIMEOUT`, turnstile giả lập chỉ giữ giao dịch khoảng 0,5 giây, nên phải gửi lượt quét và kill kiosk bằng lệnh,
không kịp bấm tay. Lấy "Token dạng chữ" trên trang QR (hạn 15 giây) rồi chạy ngay:

```powershell
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=TIMEOUT"
$token = '<dán token dạng chữ>'
@{ token = $token; direction = 'IN' } | ConvertTo-Json | Set-Content -Encoding ascii "$env:TEMP\scan.json"
Start-Process curl.exe -NoNewWindow -ArgumentList '-s', '-X', 'POST', 'http://localhost:8082/api/scan', '-H', 'Content-Type:application/json', '-d', "`"@$env:TEMP\scan.json`""
Start-Sleep -Milliseconds 100
docker kill tmc-attendance-kiosk-1-1                                   # kiosk sập khi giao dịch đang PENDING
docker compose -f infra/docker-compose.yml start kiosk-1               # đợi ~5 giây cho kiosk lên lại
Invoke-RestMethod http://localhost:8082/api/verification -Headers @{Authorization="Bearer $guard"}
```

Kết quả mong đợi: curl không nhận được phản hồi (kiosk đã sập), nhưng giao dịch vẫn còn vì đã ghi PENDING xuống SQLite
trước khi mở cổng (write-before-open). Lúc khởi động, `PendingTransactionRecovery` đối soát mọi bản ghi PENDING.
Turnstile giả lập mất trạng thái khi kiosk sập nên không trả lời được, giao dịch chuyển sang `PENDING_VERIFICATION`
và hiện trong danh sách chờ bảo vệ ở trên; bảo vệ kết luận ở bước 6.

Log `Đối soát ... giao dịch` của kiosk chỉ in khi turnstile trả lời được (xác nhận hoặc lỗi); trường hợp chưa rõ chỉ ghi ở mức debug,
nên với turnstile giả lập thì xem `/api/verification` thay vì log.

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

Load test đăng ký thiết bị mới cho E0001 … E0200. Mỗi nhân viên chỉ có một thiết bị hoạt động, nên thiết bị đã đăng ký ở bước 1
bị thu hồi và kiosk báo "Thiết bị chưa đăng ký hoặc đã bị thu hồi". Vì vậy để bước này cuối cùng; muốn quét lại bằng điện thoại thì
bấm "Gỡ thiết bị khỏi trình duyệt này" rồi đăng ký lại.
