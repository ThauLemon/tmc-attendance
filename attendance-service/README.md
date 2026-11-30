# attendance-service

Dịch vụ trung tâm tiếp nhận sự kiện chấm công từ các kiosk qua RabbitMQ, lưu trữ bền vững vào PostgreSQL (idempotent) và cung cấp API tra cứu/hậu kiểm.

## Chức năng chính

1. **Idempotent Consumer (ADR-04, NFR-02):**
   - `AttendanceEventListener` lắng nghe queue `attendance.recorded` (exchange `tmc.attendance`, routing key `attendance.recorded`).
   - `AttendanceRecordRepository.insertIfAbsent` dùng `ON CONFLICT (transaction_id) DO NOTHING` để loại bỏ bản ghi gửi lặp khi kiosk mất ack.
   - Message lỗi không bị requeue vô hạn (`default-requeue-rejected: false`) mà chuyển sang Dead-Letter Queue `attendance.recorded.dlq`.
2. **Phát hiện QR dùng lặp giữa các kiosk (ADR-09, Issue 2):**
   - Khi nhận bản ghi mới (`transaction_id` chưa tồn tại) nhưng phát hiện `nonce` đã xuất hiện ở giao dịch khác (ví dụ quét cùng mã QR ở 2 kiosk khi mất WAN), hệ thống tự động gắn cờ `flagged = true` với lý do `DUPLICATE_QR_NONCE`.
3. **API tra cứu:**
   - `GET /api/attendance?employeeId=<id>`: lịch sử chấm công của nhân viên.
   - `GET /api/attendance/count`: trả về `{"total": <tổng>, "flagged": <số bản ghi bất thường>}`.
   - `GET /api/attendance/flagged`: danh sách bản ghi bị gắn cờ bất thường.
   - `GET /api/attendance/pending-verification`: danh sách bản ghi chờ xác minh turnstile (`PENDING_VERIFICATION`, ADR-10).

## Phụ thuộc

- `contracts`: dùng `AttendanceEvent`, `AttendanceMessaging`.
- `RabbitMQ` (cổng `5672`) và `PostgreSQL` (cổng `5432`, DB `attendance`).

## Cách chạy

### Chạy toàn hệ thống bằng Docker (khuyến nghị)
```bash
docker compose -f infra/docker-compose.yml up --build -d
```

### Chạy độc lập trong IDE / Maven
```bash
docker compose -f infra/docker-compose.yml up -d rabbitmq postgres
mvn -pl attendance-service spring-boot:run
```

### Chạy kiểm thử (Testing)

#### 1. Chạy Unit Test toàn repo
* Nếu máy đã cài Maven & JDK 21:
  ```cmd
  mvn verify
  ```
* Nếu chạy qua Docker (không cần cài Maven/JDK):
  ```cmd
  docker run --rm -v "%CD%:/src" -v m2-cache:/root/.m2 -w /src maven:3.9-eclipse-temurin-21 mvn verify
  ```

#### 2. Chạy Unit Test riêng module `kiosk-agent` và `attendance-service`
```cmd
docker run --rm -v "%CD%:/src" -v m2-cache:/root/.m2 -w /src maven:3.9-eclipse-temurin-21 mvn -pl kiosk-agent,attendance-service -am test
```

#### 3. Test luồng End-to-End (Online) trên Docker Compose
Khởi động toàn bộ hệ thống:
```cmd
docker compose -f infra/docker-compose.yml down -v
docker compose -f infra/docker-compose.yml up --build -d
```
Quét thử 1 lượt tại `kiosk-1` và kiểm tra số bản ghi trên `attendance-service`:
```cmd
curl -X POST http://localhost:8082/api/scan -H "Content-Type: application/json" -d "{\"token\":\"EMP:E0001\",\"direction\":\"IN\"}"
curl http://localhost:8084/api/attendance/count
```

#### 4. Test ngắt/nối WAN 50 lượt (Store-and-Forward & Backoff)
```cmd
:: 1. Ngắt kết nối WAN tới RabbitMQ
docker network disconnect tmc-attendance_default tmc-attendance-rabbitmq-1

:: 2. Quét 50 lượt khi mất WAN (kiosk vẫn mở cổng và lưu SQLite)
for /L %i in (1,1,50) do @curl -s -X POST http://localhost:8082/api/scan -H "Content-Type: application/json" -d "{\"token\":\"EMP:E00%i\",\"direction\":\"IN\"}" > nul

:: 3. Kiểm tra hàng đợi chờ đồng bộ và exponential backoff tại kiosk-1
curl http://localhost:8082/api/sync/status

:: 4. Nối lại WAN (giữ nguyên alias rabbitmq trong Docker network)
docker network connect --alias rabbitmq tmc-attendance_default tmc-attendance-rabbitmq-1

:: 5. Đợi vài giây và kiểm tra lại trung tâm (tổng bản ghi tăng đủ, pendingCount về 0)
curl http://localhost:8084/api/attendance/count
curl http://localhost:8082/api/sync/status
```

#### 5. Kiểm tra danh sách bản ghi bị gắn cờ / chờ xác minh
```cmd
curl http://localhost:8084/api/attendance/flagged
curl http://localhost:8084/api/attendance/pending-verification
```

