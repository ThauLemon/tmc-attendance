# audit-lib

Thư viện dùng chung cung cấp **nhật ký kiểm toán bất biến (append-only)** và **RBAC tối thiểu** cho các dịch vụ trong hệ thống TMC Attendance.

## Giao diện và thành phần chính

- `com.tmc.attendance.contracts.IAuditWriter` ← **`JdbcAuditWriter`**: chỉ thực thi `INSERT INTO audit_log`, hoàn toàn không có `UPDATE`/`DELETE` (ISP).
- **`IAuditReader`** ← **`JdbcAuditReader`**: tách riêng giao diện chỉ đọc (`SELECT ... LIMIT ?`) cho màn hình/API tra cứu của `HR`/`ADMIN`.
- Gói `com.tmc.attendance.audit.rbac`:
  - `Role` (`EMPLOYEE`, `GUARD`, `HR`, `ADMIN`, `KIOSK_AGENT`) & `Permission` (8 quyền tối thiểu).
  - `RbacPolicy`: ma trận phân quyền bất biến tách riêng khỏi logic kiểm tra (SRP/OCP).
  - `IRbacAuthorizer` ← `DefaultRbacAuthorizer`: kiểm tra quyền theo `RbacPolicy`, tự động ghi sự kiện `RBAC_DENIED` qua `IAuditWriter` khi từ chối truy cập (DIP).
  - `RbacRouteRule`, `RbacHttpHeaders`, `RbacHandlerInterceptor`: bộ lọc Spring MVC bảo vệ API theo nguyên tắc *fail-closed* (`401` khi thiếu/sai header `X-Actor-Id`, `X-Actor-Role`; `403` khi sai vai trò hoặc `EMPLOYEE` cố tra cứu chấm công của người khác).

## Phụ thuộc

- Bắt buộc: `contracts`, `spring-jdbc`.
- Tùy chọn (`<optional>true</optional>` cho dịch vụ Web MVC): `spring-webmvc`, `jakarta.servlet-api`.
- Kiểm thử: `junit-jupiter`, `spring-test`, `h2` (chế độ `MODE=PostgreSQL` chạy trực tiếp `audit-schema.sql`).

## Phân quyền bất biến ở tầng PostgreSQL

Script [infra/postgres-init/01-audit-rbac.sql](../infra/postgres-init/01-audit-rbac.sql) được mount tự động vào PostgreSQL trong [infra/docker-compose.yml](../infra/docker-compose.yml):
- Tạo bảng `audit_log` và các chỉ mục theo `occurred_at`, `actor`, `action`.
- Tạo trigger `trg_audit_log_immutable` chặn mọi thao tác `UPDATE`, `DELETE`, `TRUNCATE` trên `audit_log` (ngay cả với superuser).
- Tạo 2 DB role đặc quyền tối thiểu:
  - `audit_writer`: **chỉ** được `INSERT` (và dùng sequence `audit_log_id_seq`).
  - `audit_reader`: **chỉ** được `SELECT`.

## Cách chạy kiểm thử

### 1. Chạy unit test module `audit-lib` và `attendance-service`
```bash
mvn -pl audit-lib,attendance-service -am verify
```

### 2. Demo RBAC và Audit Log qua Docker Compose
```bash
# Khởi tạo sạch volume để PostgreSQL chạy init script phân quyền 01-audit-rbac.sql
docker compose -f infra/docker-compose.yml down -v
docker compose -f infra/docker-compose.yml up --build -d

# 1) Thiếu header -> 401 Unauthorized (ghi RBAC_UNAUTHENTICATED vào audit_log)
curl -i http://localhost:8084/api/audit

# 2) EMPLOYEE cố đọc audit log -> 403 Forbidden (ghi RBAC_DENIED vào audit_log)
curl -i -H "X-Actor-Id: E0001" -H "X-Actor-Role: EMPLOYEE" http://localhost:8084/api/audit

# 3) EMPLOYEE xem chấm công của chính mình -> 200 OK; xem của người khác -> 403 Forbidden
curl -i -H "X-Actor-Id: E0001" -H "X-Actor-Role: EMPLOYEE" "http://localhost:8084/api/attendance?employeeId=E0001"
curl -i -H "X-Actor-Id: E0001" -H "X-Actor-Role: EMPLOYEE" "http://localhost:8084/api/attendance?employeeId=E0002"

# 4) HR đọc danh sách audit log -> 200 OK (thấy các sự kiện RBAC_UNAUTHENTICATED, RBAC_DENIED vừa ghi)
curl -i -H "X-Actor-Id: HR01" -H "X-Actor-Role: HR" http://localhost:8084/api/audit

# 5) Kiểm chứng DB chặn UPDATE/DELETE trên bảng audit_log
docker compose -f infra/docker-compose.yml exec postgres psql -U audit_writer -d attendance -c "DELETE FROM audit_log;"
docker compose -f infra/docker-compose.yml exec postgres psql -U tmc -d attendance -c "DELETE FROM audit_log;"
```
