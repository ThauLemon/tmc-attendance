# Hướng dẫn chạy demo từng bước

Tài liệu này dành cho người chưa đọc code. Làm lần lượt từ trên xuống: mỗi kịch bản ghi rõ chứng minh yêu cầu nào,
gõ lệnh gì, và kết quả đúng trông như thế nào. Mọi lệnh chạy trong **PowerShell** trên Windows.

Bản tóm tắt ngắn cho người đã quen hệ thống: [demo.md](demo.md).

| Kịch bản | Chứng minh | Thời gian |
|---|---|---|
| [A. Quét QR thành công](#a-quét-qr-thành-công--nfr-01) | NFR-01: độ trễ thấp | 1 phút |
| [B. QR hết hạn (chụp màn hình)](#b-qr-hết-hạn-ảnh-chụp-màn-hình--issue-2) | Issue 2 | 1 phút |
| [C. QR dùng lại](#c-qr-dùng-lại--issue-2) | Issue 2: nonce dùng một lần | 30 giây |
| [D. QR giả, sửa chữ ký](#d-qr-giả-sửa-chữ-ký--adr-08) | ADR-08: chữ ký ECDSA | 30 giây |
| [E. Anti-passback](#e-anti-passback) | Vào hai lần liên tiếp bị chặn | 1 phút |
| [F. Điện thoại offline](#f-điện-thoại-offline--issue-1-adr-08) | Issue 1, ADR-08 | 1 phút |
| [G. Mất WAN + QR trùng ở hai kiosk](#g-mất-wan-50-lượt--qr-trùng-ở-hai-kiosk--nfr-02-issue-1-issue-2) | NFR-02, Issue 1, Issue 2 | 3 phút |
| [H. Turnstile timeout, bảo vệ kết luận](#h-turnstile-timeout-bảo-vệ-kết-luận--adr-10) | ADR-10 | 2 phút |
| [I. Kill kiosk giữa giao dịch](#i-kill-kiosk-giữa-giao-dịch--adr-10) | ADR-10, write-before-open | 2 phút |
| [J. Phân quyền và nhật ký kiểm toán](#j-phân-quyền-và-nhật-ký-kiểm-toán--nfr-03) | NFR-03 | 1 phút |
| [K. Load test 800 lượt](#k-load-test-800-lượt--nfr-01) | NFR-01: p95 | 1 phút |

Làm theo đúng thứ tự trên. **K phải để cuối** vì load test thu hồi thiết bị đã đăng ký ở bước chuẩn bị.

---

## 0. Chuẩn bị một lần

### 0.1. Docker Desktop

Mở Docker Desktop, đợi góc dưới bên trái hiện **Engine running**. Kiểm tra:

```powershell
docker version
```

Phải thấy cả phần `Client` và `Server`. Nếu báo `docker is not recognized`, chạy dòng sau rồi thử lại
(Docker Desktop cài cho riêng người dùng nằm ở đây):

```powershell
$env:Path += ";$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin"
```

### 0.2. Khởi động hệ thống

```powershell
cd D:\ThauLemon\bku\study\hk261\ktpm\btl
docker compose -f infra/docker-compose.yml down -v
docker compose -f infra/docker-compose.yml up --build -d
docker compose -f infra/docker-compose.yml --profile tools build load-test
```

- `down -v` xóa sạch dữ liệu cũ để số liệu demo bắt đầu từ 0. Bỏ dòng này nếu muốn giữ dữ liệu.
- Lần đầu build mất 5–10 phút. Các lần sau dưới 1 phút.

Đợi đến khi cả 4 service báo `UP` (khoảng 30 giây sau khi container chạy):

```powershell
8081, 8082, 8083, 8084 | ForEach-Object { "$_ : " + (Invoke-RestMethod "http://localhost:$_/actuator/health").status }
```

| Thành phần | Địa chỉ |
|---|---|
| Trang QR nhân viên | http://localhost:8081 |
| Màn hình kiosk-1 (cổng 1) | http://localhost:8082 |
| Màn hình kiosk-2 (cổng 2) | http://localhost:8083 |
| attendance-service (trung tâm) | http://localhost:8084 |
| RabbitMQ (giao diện quản lý) | http://localhost:15672, `tmc` / `tmc` |

### 0.3. Nạp các lệnh tiện ích vào PowerShell

Dán **nguyên khối** dưới đây vào cửa sổ PowerShell sẽ dùng để demo. Khối này chỉ tạo vài hàm tắt, không thay đổi hệ thống.
Mở cửa sổ PowerShell mới thì phải dán lại.

```powershell
cd D:\ThauLemon\bku\study\hk261\ktpm\btl
Set-ExecutionPolicy -Scope Process Bypass -Force          # cho phép chạy infra/chaos.ps1 trong cửa sổ này
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { $env:Path += ";$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin" }
[Console]::OutputEncoding = [Text.Encoding]::UTF8

# Đọc phản hồi JSON đúng tiếng Việt (PowerShell 5.1 mặc định đọc sai dấu).
function Read-Utf8($resp) { [Text.Encoding]::UTF8.GetString($resp.RawContentStream.ToArray()) | ConvertFrom-Json }

# Đăng nhập, trả về access token.
function Get-Token($User, $Pass) {
    (Invoke-RestMethod -Method Post http://localhost:8081/api/auth/login -ContentType 'application/json' `
        -Body (@{ username = $User; password = $Pass } | ConvertTo-Json)).token
}

# Gọi API (mặc định GET). Lỗi thì in mã HTTP, ví dụ 403.
function Invoke-Api($Url, $Token, $Method = 'Get') {
    try {
        $h = @{}; if ($Token) { $h.Authorization = "Bearer $Token" }
        Read-Utf8 (Invoke-WebRequest -UseBasicParsing -Method $Method $Url -Headers $h)
    } catch { 'HTTP ' + [int]$_.Exception.Response.StatusCode }
}

# Gửi một lượt quét tới kiosk. Mặc định lấy token đang có trong clipboard.
function Send-Scan([int]$Port = 8082, [string]$Direction = 'IN', [string]$Token = ((Get-Clipboard) -join '').Trim()) {
    $body = [Text.Encoding]::UTF8.GetBytes((@{ token = $Token; direction = $Direction } | ConvertTo-Json -Compress))
    $r = Read-Utf8 (Invoke-WebRequest -UseBasicParsing -Method Post "http://localhost:$Port/api/scan" -ContentType 'application/json' -Body $body)
    $kq = if ($r.status) { $r.status } else { 'TỪ CHỐI' }
    "kiosk $Port, $Direction -> $kq | cổng mở: $($r.gateOpened) | $($r.latencyMs) ms | $($r.reason)"
}

# Số bản ghi ở trung tâm.
function Show-Count { Invoke-Api http://localhost:8084/api/attendance/count }

# Bảo vệ kết luận mọi giao dịch đang chờ ở kiosk-1.
function Resolve-Pending([string]$Result = 'CONFIRMED') {
    foreach ($e in @(Invoke-Api http://localhost:8082/api/verification $guard)) {
        if (-not $e.transactionId) { continue }
        Invoke-RestMethod -Method Post "http://localhost:8082/api/verification/$($e.transactionId)/resolve?result=$Result" `
            -Headers @{ Authorization = "Bearer $guard" } | Out-Null
        "Bảo vệ kết luận $($e.transactionId) ($($e.direction)) -> $Result"
    }
}

$hr = Get-Token 'hr01' 'Tmc@2026'
$guard = Get-Token 'guard01' 'Tmc@2026'
$admin = Get-Token 'admin' 'Tmc@2026'
'Sẵn sàng.'
```

Tài khoản demo được tạo sẵn:

| Tài khoản | Mật khẩu | Vai trò |
|---|---|---|
| `E0001` … `E1400` | PIN `123456` | Nhân viên |
| `guard01` | `Tmc@2026` | Bảo vệ |
| `hr01` | `Tmc@2026` | Nhân sự |
| `admin` | `Tmc@2026` | Quản trị |

### 0.4. Đăng ký "điện thoại" của nhân viên

Dùng trình duyệt trên máy tính đóng vai điện thoại.

1. Mở http://localhost:8081, nhập `E0001`, PIN `123456`, tên thiết bị tùy ý, bấm **Đăng nhập và đăng ký thiết bị**.
2. Trang hiện mã QR, đổi mỗi 15 giây. Mở mục **Token dạng chữ (dùng khi kiosk không quét được)**: ô này chứa đúng nội dung của mã QR.
3. Cho kiosk tải khóa của thiết bị mới ngay (nếu không, kiosk tự tải sau tối đa 30 giây):

```powershell
Invoke-RestMethod -Method Post http://localhost:8082/api/device-keys/refresh
Invoke-RestMethod -Method Post http://localhost:8083/api/device-keys/refresh
```

`deviceCount` phải lớn hơn 0.

### Cách "quét" QR trong demo

Có hai cách, chọn một:

- **Trên giao diện kiosk** (đẹp khi quay video): mở http://localhost:8082, chọn hướng **Vào/Ra**, copy token dạng chữ ở trang QR,
  dán vào ô "Dán token…" rồi bấm **Gửi lượt quét**. Có webcam thì bấm **Bật camera và quét QR** và đưa mã QR trên điện thoại vào camera.
- **Bằng lệnh** (nhanh, ít thao tác): bôi đen và copy token dạng chữ (Ctrl+C), rồi gõ `Send-Scan`. Hàm tự lấy token trong clipboard.

Token chỉ sống **15 giây** (cộng 3 giây lệch giờ). Copy xong thì quét ngay. Bị báo "QR đã hết hạn" ngoài ý muốn thì copy token mới và làm lại.

---

## A. Quét QR thành công → NFR-01

**Làm:** copy token mới, rồi:

```powershell
Send-Scan 8082 IN
Start-Sleep 3; Show-Count
```

**Kết quả đúng:**

```
kiosk 8082, IN -> CONFIRMED | cổng mở: True | 91 ms |
flagged total
------- -----
      0     1
```

**Nói khi thuyết trình:** kiosk tự kiểm QR tại chỗ, mở cổng trong khoảng 100 ms (yêu cầu ≤ 2 giây).
Vài giây sau bản ghi đã nằm ở trung tâm qua RabbitMQ.

## B. QR hết hạn (ảnh chụp màn hình) → Issue 2

**Làm:** copy token mới, **đợi 20 giây**, rồi:

```powershell
Send-Scan 8082 OUT
```

**Kết quả đúng:** `TỪ CHỐI | cổng mở: False | ... | QR đã hết hạn (20 giây), hãy mở lại ứng dụng`

**Nói:** ảnh chụp màn hình mã QR gửi cho người khác chỉ dùng được 15 giây.

## C. QR dùng lại → Issue 2

**Làm:** copy token mới, quét ra; rồi dùng lại **đúng token đó** để quét vào (giả lập người khác cầm ảnh QR đi vào):

```powershell
Send-Scan 8082 OUT
Send-Scan 8082 IN
```

**Kết quả đúng:** lần đầu `CONFIRMED`, lần hai `TỪ CHỐI ... QR này đã được dùng, hãy chờ mã mới`.

**Nói:** mỗi QR có một nonce ngẫu nhiên; kiosk nhớ nonce đã dùng nên quét lại bị chặn ngay trong 15 giây đó.

Lần quét lại phải **đổi hướng**. Kiosk kiểm theo thứ tự: hạn dùng → chữ ký → anti-passback → nonce. Quét lại cùng hướng
thì anti-passback chặn trước, màn hình báo anti-passback chứ không phải "đã được dùng".

## D. QR giả, sửa chữ ký → ADR-08

**Làm:** copy token mới, rồi sửa 4 ký tự cuối của chữ ký:

```powershell
$t = ((Get-Clipboard) -join '').Trim()
Send-Scan 8082 IN ($t.Substring(0, $t.Length - 4) + 'AAAA')
```

**Kết quả đúng:** `TỪ CHỐI ... Chữ ký QR không hợp lệ`

**Nói:** QR được ký bằng khóa ECDSA nằm trong trình duyệt của điện thoại, không xuất ra được.
Sửa bất kỳ ký tự nào, hay tự tạo QR cho người khác, đều không qua được.

## E. Anti-passback

**Làm:** xem trạng thái hiện tại của E0001 ở kiosk-1. Sau A–D, lượt thành công gần nhất là **Ra** (OUT).
Copy token mới cho mỗi lần quét:

```powershell
Send-Scan 8082 IN     # vào: được
Send-Scan 8082 IN     # copy token MỚI rồi chạy: vào lần nữa
```

**Kết quả đúng:** lần đầu `CONFIRMED`; lần hai (dù token mới hợp lệ) `TỪ CHỐI ... Anti-passback: nhân viên đang ở trong, chưa quét ra`.

**Nói:** chặn kiểu quét vào xong đưa điện thoại ra ngoài cho người khác quét tiếp.

Sau kịch bản này E0001 đang ở **trong**. Quét một lượt `Send-Scan 8082 OUT` (token mới) để đưa về trạng thái **ngoài** trước khi sang F.

## F. Điện thoại offline → Issue 1, ADR-08

**Làm trên máy tính:**

1. Ở tab http://localhost:8081 bấm **F12** → tab **Network** → đổi **No throttling** thành **Offline**.
2. Dòng trạng thái trên trang đổi thành "Đang offline: QR vẫn được sinh trên máy và vẫn qua cổng được." Mã QR vẫn đổi mỗi 15 giây.
3. Copy token mới, chạy `Send-Scan 8082 IN` → `CONFIRMED`.
4. Đổi lại **No throttling**.

**Làm trên điện thoại thật (tùy chọn):** WebCrypto chỉ chạy trên HTTPS hoặc localhost, nên phải mở trang qua tunnel HTTPS, ví dụ
`cloudflared tunnel --url http://localhost:8081`, rồi mở địa chỉ `https://...trycloudflare.com` trên điện thoại, đăng ký thiết bị,
bật chế độ máy bay và quét vào camera của kiosk.

**Nói:** điện thoại chỉ cần mạng lúc đăng ký. Sau đó QR được ký ngay trên máy, không phụ thuộc mạng ở cổng.

## G. Mất WAN 50 lượt + QR trùng ở hai kiosk → NFR-02, Issue 1, Issue 2

Kịch bản này cắt đường truyền giữa kiosk và trung tâm (tách RabbitMQ khỏi mạng), rồi chứng minh:
kiosk vẫn mở cổng, dữ liệu không mất, không trùng; và một QR quét ở hai cổng cùng lúc thì bị gắn cờ.

**Bước 1. Ghi lại số bản ghi và cắt WAN**

```powershell
Show-Count
./infra/chaos.ps1 -Action wan-down
```

**Bước 2. Cùng một QR ở hai kiosk.** Copy token mới, chạy ngay hai dòng (cùng một token trong clipboard):

```powershell
Send-Scan 8082 OUT
Send-Scan 8083 OUT
```

Kết quả: **cả hai đều `CONFIRMED`**. Khi mất WAN, hai kiosk không biết nonce của nhau; đây là đánh đổi đã chấp nhận ở ADR-09,
phát hiện bù ở trung tâm sau khi có mạng lại.
Dùng `OUT` vì sau F, E0001 đang ở trong theo kiosk-1 (kiosk-2 chưa thấy E0001 nên hướng nào cũng qua).
Nếu một kiosk báo anti-passback thì đổi cả hai dòng thành `IN` với token mới.

**Bước 3. 50 nhân viên khác quét trong lúc mất WAN**

```powershell
docker compose -f infra/docker-compose.yml --profile tools run --rm --no-deps load-test --kiosk http://kiosk-1:8080 --identity http://identity-service:8080 --scans 50 --devices 25 --concurrency 10 --first-employee 501
```

Kết quả: bảng có `CONFIRMED | 50`, `Lỗi kết nối | 0`. **Bắt buộc có `--no-deps`**, thiếu nó Docker sẽ tự khởi động lại RabbitMQ
và nối lại WAN giữa chừng.

**Bước 4. Xem dữ liệu đang tồn ở kiosk, trung tâm chưa nhận được gì**

```powershell
Start-Sleep 20
Invoke-Api http://localhost:8082/api/sync/status
Show-Count
```

Kết quả: `pendingCount` khoảng 51, `consecutiveFailures` tăng dần (đang thử lại với backoff 2 → 4 → 8 … giây);
`total` ở trung tâm **không đổi** so với bước 1.

**Bước 5. Nối lại WAN và đối chiếu**

```powershell
./infra/chaos.ps1 -Action wan-up
Start-Sleep 30
Show-Count
Invoke-Api http://localhost:8084/api/attendance/flagged $hr | Format-Table employee_id, kiosk_id, direction, scanned_at, nonce, flagged
```

Kết quả đúng:

- `total` tăng **đúng 52** so với bước 1 (50 lượt load test + 2 lượt quét tay). Không mất, không trùng.
  Chưa đủ thì đợi thêm rồi gọi lại `Show-Count`: backoff tối đa 60 giây.
- `flagged` = 2: hai bản ghi của E0001 ở kiosk-1 và kiosk-2, **cùng nonce**, bị gắn cờ `DUPLICATE_QR_NONCE` cho nhân sự xem xét.

## H. Turnstile timeout, bảo vệ kết luận → ADR-10

Turnstile là cổng xoay. Kịch bản: kiosk ra lệnh mở nhưng cổng không trả lời, không biết người đã qua hay chưa.

```powershell
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=TIMEOUT"
Send-Scan 8082 IN                                     # copy token mới trước
Invoke-Api http://localhost:8082/api/verification $guard | Format-Table transactionId, employeeId, direction, status
Start-Sleep 5
Invoke-Api http://localhost:8084/api/attendance/pending-verification $hr | Format-Table transaction_id, employee_id, status
```

Kết quả: lượt quét trả về `PENDING_VERIFICATION`; giao dịch hiện trong danh sách chờ của bảo vệ và ở trung tâm.

Bảo vệ xem camera rồi kết luận:

```powershell
Resolve-Pending CONFIRMED                             # hoặc FAILED nếu người đó không qua
Start-Sleep 5
Invoke-Api http://localhost:8084/api/attendance/pending-verification $hr      # danh sách rỗng
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=OK"
```

**Nói:** không đoán bừa; giao dịch chưa rõ được giữ lại và người có thẩm quyền kết luận, có ghi nhật ký.

## I. Kill kiosk giữa giao dịch → ADR-10

Kiosk sập đúng lúc đang chờ cổng mở. Cổng giả lập chỉ giữ giao dịch khoảng 0,5 giây nên phải gửi lượt quét và kill kiosk bằng lệnh.

Copy token mới, rồi dán **cả khối** và Enter:

```powershell
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=TIMEOUT"
@{ token = ((Get-Clipboard) -join '').Trim(); direction = 'OUT' } | ConvertTo-Json | Set-Content -Encoding ascii "$env:TEMP\scan.json"
Start-Process curl.exe -NoNewWindow -ArgumentList '-s', '-X', 'POST', 'http://localhost:8082/api/scan', '-H', 'Content-Type:application/json', '-d', "`"@$env:TEMP\scan.json`""
Start-Sleep -Milliseconds 100
docker kill tmc-attendance-kiosk-1-1
docker compose -f infra/docker-compose.yml start kiosk-1
Start-Sleep 8
Invoke-Api http://localhost:8082/api/verification $guard | Format-Table transactionId, employeeId, direction, status, scannedAt
```

Kết quả đúng:

- curl **không in gì** (kiosk chết trước khi kịp trả lời).
- Sau khi kiosk chạy lại, giao dịch vẫn còn, trạng thái `PENDING_VERIFICATION`.

Kết thúc:

```powershell
Resolve-Pending FAILED
Invoke-RestMethod -Method Post "http://localhost:8082/api/simulator/mode?value=OK"
```

**Nói:** kiosk ghi giao dịch `PENDING` xuống SQLite **trước** khi mở cổng (write-before-open).
Khởi động lại thì `PendingTransactionRecovery` đối soát; không hỏi được cổng nên chuyển cho bảo vệ, không mất lượt nào.

Danh sách rỗng? Có thể lượt quét bị từ chối vì anti-passback: đổi `direction = 'OUT'` thành `'IN'`, copy token mới, chạy lại.

## J. Phân quyền và nhật ký kiểm toán → NFR-03

```powershell
$emp = Get-Token 'E0002' '123456'
Invoke-Api "http://localhost:8084/api/attendance?employeeId=E0001" $emp       # nhân viên xem của người khác
Invoke-Api "http://localhost:8084/api/attendance?employeeId=E0001" $hr | Format-Table direction, kiosk_id, scanned_at, status
Invoke-Api http://localhost:8084/api/attendance/flagged                        # không đăng nhập
Invoke-Api "http://localhost:8081/api/audit?limit=20" $guard                   # bảo vệ xem audit
Invoke-Api "http://localhost:8081/api/audit?limit=10" $admin | Format-Table occurred_at, actor, action, target, detail
docker exec tmc-attendance-postgres-1 psql -U tmc -d attendance -c "select actor, action, target, detail from attendance.audit_log order by id desc limit 5;"
```

Kết quả đúng:

| Lệnh | Kết quả |
|---|---|
| E0002 xem chấm công của E0001 | `HTTP 403` |
| hr01 xem chấm công của E0001 | Danh sách bản ghi |
| Không đăng nhập | `HTTP 401` |
| guard01 xem audit log | `HTTP 403` |
| admin xem audit log | Có các dòng `DENIED_VIEW_AUDIT_LOG`, `LOGIN_SUCCESS` … |
| Audit của attendance-service | Có dòng `E0002 | DENIED_VIEW_ATTENDANCE` |

**Nói:** quyền kiểm ở từng API theo vai trò; mọi lần truy cập, kể cả bị từ chối, đều ghi vào nhật ký chỉ ghi thêm.

## K. Load test 800 lượt → NFR-01

```powershell
Show-Count
docker compose -f infra/docker-compose.yml --profile tools run --rm --no-deps load-test
Start-Sleep 20
Show-Count
```

Kết quả đúng: `CONFIRMED | 800`, `Lỗi kết nối | 0`, `p95` khoảng 280 ms, dòng cuối `NFR-01 (p95 ≤ 2000 ms): ĐẠT`.
`total` tăng đúng 800 (chưa đủ thì đợi thêm vài giây).

Load test đăng ký thiết bị mới cho E0001 … E0200, nên thiết bị ở bước 0.4 **bị thu hồi**. Muốn demo lại với trang QR:
bấm **Gỡ thiết bị khỏi trình duyệt này** (trong trình duyệt app Claude không hiện hộp xác nhận thì dùng Chrome/Edge),
đăng ký lại, rồi chạy lại hai lệnh `device-keys/refresh` ở bước 0.4.

---

## Tắt và dọn dẹp

```powershell
docker compose -f infra/docker-compose.yml stop            # tắt, giữ dữ liệu
docker compose -f infra/docker-compose.yml down -v         # xóa container và dữ liệu
docker compose -f infra/docker-compose.yml down -v --rmi all   # xóa luôn image để lấy lại dung lượng ổ C
```

## Xử lý sự cố

| Hiện tượng | Nguyên nhân và cách sửa |
|---|---|
| `docker is not recognized` | Chạy dòng thêm PATH ở bước 0.1 |
| Docker Desktop báo *Virtual Machine Platform is not enabled* | Chạy `wsl --install --no-distribution` bằng PowerShell admin rồi **Restart** máy (Shut down không đủ) |
| `Invoke-RestMethod : Unable to connect` ngay sau `up` | Service chưa khởi động xong; đợi rồi chạy lại lệnh kiểm tra health |
| Kiosk báo "QR đã hết hạn" dù vừa copy | Token quá 15 giây; copy token mới và quét ngay. Kiểm tra đồng hồ máy đúng giờ |
| Kiosk báo "Thiết bị chưa đăng ký hoặc đã bị thu hồi" | Kiosk chưa tải khóa: chạy `device-keys/refresh`. Hoặc thiết bị đã bị load test thu hồi: đăng ký lại (xem K). Sau `down -v` cũng phải gỡ thiết bị và đăng ký lại |
| Kiosk báo anti-passback ngoài ý muốn | Đổi hướng `IN`/`OUT`. Mỗi kiosk nhớ trạng thái riêng của từng nhân viên |
| Ở G, trung tâm vẫn nhận dữ liệu khi "mất WAN" | Lệnh load test thiếu `--no-deps` nên RabbitMQ đã được nối lại. Chạy `wan-down` và làm lại |
| `chaos.ps1 cannot be loaded because running scripts is disabled` | Chưa chạy dòng `Set-ExecutionPolicy -Scope Process Bypass -Force` ở bước 0.3 |
| Tiếng Việt trong kết quả bị lỗi dấu | Dùng hàm `Send-Scan`/`Invoke-Api` ở bước 0.3 thay vì `Invoke-RestMethod` trực tiếp |
| Cổng 5432, 5672 hoặc 808x đang bị chiếm | Tắt PostgreSQL/RabbitMQ cài sẵn trên máy, hoặc chương trình đang dùng cổng đó |
