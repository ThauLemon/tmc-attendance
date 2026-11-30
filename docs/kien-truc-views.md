# Các view kiến trúc (khớp với code M2)

Kiến trúc giữ nguyên M1: **Service-based + xử lý tại kiosk + hàng đợi**. Sơ đồ viết bằng Mermaid, GitHub hiển thị trực tiếp;
có thể xuất ảnh để dán vào report.

## 1. Module view: phân rã và phụ thuộc

```mermaid
flowchart TB
  contracts["contracts<br/>interface, DTO, QrToken, QrTokenSigner"]
  auditlib["audit-lib<br/>IAuditWriter cài JDBC, RBAC (token HMAC, RbacPolicy, RbacInterceptor)"]
  identity["identity-service<br/>account, device, audit, config + employee-qr-web"]
  kiosk["kiosk-agent<br/>AccessService, qr/*, SQLite store, sync, recovery, simulator"]
  attendance["attendance-service<br/>listener idempotent, repository, query API"]
  loadtest["load-test"]
  auditlib --> contracts
  identity --> contracts
  identity --> auditlib
  kiosk --> contracts
  kiosk --> auditlib
  attendance --> contracts
  attendance --> auditlib
  loadtest --> contracts
```

Quy tắc phụ thuộc: mũi tên chỉ đi xuống `contracts`/`audit-lib`, không service nào phụ thuộc service khác ở mức code.
Các service chỉ nói chuyện qua HTTP hoặc RabbitMQ.

### Module view chi tiết: kiosk-agent

```mermaid
flowchart LR
  subgraph kiosk-agent
    KC[KioskController] --> AS[AccessService]
    AS --> IQ[(IQrValidator)]
    AS --> IG[(IGateController)]
    AS --> IS[(IAttendanceStore)]
    SQV[qr.SignedQrValidator] -.cài.-> IQ
    SQV --> DIR[(IDeviceKeyDirectory)]
    SQV --> RULES["QrValidationRule:<br/>Freshness, DeviceSignature,<br/>AntiPassback, NonceReplay"]
    RULES --> NR[(INonceRegistry)]
    RULES --> PT[(IPresenceTracker)]
    SYNCJ[qr.DeviceKeySyncJob] --> SRC[(IDeviceKeySource)]
    TS[TurnstileSimulator] -.cài.-> IG
    SAS[SqliteAttendanceStore] -.cài.-> IS
    ASW[AttendanceSyncWorker] --> IS
    ASW --> IP[(IAttendancePublisher)]
    RAP[RabbitAttendancePublisher] -.cài.-> IP
    PTR[PendingTransactionRecovery] --> IG
    PTR --> IS
    VC[VerificationController] --> IS
  end
```

### Module view chi tiết: identity-service

| Package | Lớp | Vai trò |
|---|---|---|
| `identity.account` | `AuthController`, `AuthService`, `PasswordHasher`, `IAccountRepository`, `JdbcAccountRepository`, `DemoDataSeeder` | Đăng nhập, cấp token |
| `identity.device` | `DeviceController`, `DeviceKeyController`, `DeviceRegistrationService`, `IDeviceRepository`, `JdbcDeviceRepository`, `DevicePublicKeys` | Đăng ký/thu hồi thiết bị, danh sách khóa cho kiosk |
| `identity.audit` | `AuditLogController` | Đọc nhật ký kiểm toán |
| `identity.config` | `IdentityConfig`, `ApiExceptionHandler` | Composition root, RBAC |
| `static/` | `index.html`, `app.js`, `sw.js` | employee-qr-web: WebCrypto, QR offline |

## 2. Component-and-connector view

```mermaid
flowchart LR
  phone["Điện thoại<br/>employee-qr-web<br/>(khóa riêng non-extractable)"]
  subgraph LAN["LAN nhà máy (vẫn chạy khi mất WAN)"]
    kiosk1["kiosk-agent 1<br/>SQLite"]
    kiosk2["kiosk-agent 2<br/>SQLite"]
    gate1["Turnstile 1"]
    edge["Site Edge Node<br/>(ADR-09, chỉ thiết kế)"]
  end
  subgraph Central["Trung tâm"]
    idsvc["identity-service"]
    mq[["RabbitMQ<br/>quorum queue + DLQ"]]
    attsvc["attendance-service"]
    pg[("PostgreSQL<br/>schema identity, attendance")]
    hr["HR/Payroll<br/>(hệ thống có sẵn)"]
  end
  phone -- "QR hiển thị trên màn hình (quang học, offline)" --> kiosk1
  phone -- "HTTPS: đăng nhập, đăng ký thiết bị (một lần)" --> idsvc
  kiosk1 -- "LAN: open / getStatus(transactionId)" --> gate1
  kiosk1 -- "HTTP mỗi 30 giây: danh sách khóa (token KIOSK)" --> idsvc
  kiosk1 -- "AMQP + publisher confirm (store-and-forward)" --> mq
  kiosk2 -- AMQP --> mq
  mq -- "AMQP, idempotent theo transactionId" --> attsvc
  attsvc --> pg
  idsvc --> pg
  attsvc -. "API xuất dữ liệu (thiết kế M1)" .-> hr
  edge -. "nonce, IN/OUT chung, khóa" .- kiosk1
  edge -. .- kiosk2
```

### Sequence: quét QR khi điện thoại và kiosk đều mất WAN (Issue 1)

```mermaid
sequenceDiagram
  participant P as Điện thoại (offline)
  participant K as kiosk-agent
  participant DB as SQLite
  participant T as Turnstile
  participant MQ as RabbitMQ (mất kết nối)
  P->>P: ký v1.deviceId.ts.nonce bằng khóa riêng (mỗi 15 giây)
  P-->>K: hiển thị QR
  K->>K: SignedQrValidator: hạn dùng, chữ ký, anti-passback, nonce
  K->>DB: INSERT PENDING (write-before-open)
  K->>T: open(transactionId)
  T-->>K: OPENED
  K->>DB: UPDATE CONFIRMED, synced=0
  loop AttendanceSyncWorker, backoff 2s → 60s
    K-xMQ: publish (thất bại, chưa đánh dấu synced)
  end
  Note over K,MQ: WAN có lại
  K->>MQ: publish, chờ confirm ack
  MQ-->>K: ack
  K->>DB: synced=1 (chỉ khi status chưa đổi)
```

### Sequence: turnstile timeout và đối soát (ADR-10)

```mermaid
sequenceDiagram
  participant K as kiosk-agent
  participant T as Turnstile
  participant R as PendingTransactionRecovery
  participant G as Bảo vệ
  participant A as attendance-service
  K->>T: open(tx)
  T--xK: timeout
  K->>K: PENDING_VERIFICATION → gửi lên A
  loop mỗi 5 giây
    R->>T: getStatus(tx)
    T-->>R: TIMEOUT (chưa rõ)
  end
  G->>K: POST /api/verification/tx/resolve?result=CONFIRMED (token SECURITY)
  K->>K: ghi audit, status=CONFIRMED, synced=0
  K->>A: gửi lại bản ghi
  A->>A: PENDING_VERIFICATION → CONFIRMED (chỉ chuyển một chiều)
```

## 3. Allocation views

### 3.1 Deployment view (docker-compose demo ↔ triển khai thật)

| Thành phần | Demo (`infra/docker-compose.yml`) | Triển khai thật |
|---|---|---|
| kiosk-agent | container `kiosk-1`, `kiosk-2`, volume SQLite riêng | Mini PC tại mỗi cổng, LAN nhà máy |
| Site Edge Node | không có | Một máy trong LAN mỗi nhà máy (ADR-09) |
| identity-service | container, cổng 8081 | Trung tâm (cloud/DC), HTTPS public cho employee-qr-web |
| attendance-service | container, cổng 8084 | Trung tâm |
| RabbitMQ | container 3.13, quorum queue | Cụm 3 node |
| PostgreSQL | container 16, schema `identity`, `attendance` | Primary + replica, backup |

### 3.2 Implementation view (module → thư mục code)

| Module trong report | Thư mục |
|---|---|
| Contracts (interface, QR token) | `contracts/` |
| Audit + RBAC dùng chung | `audit-lib/` |
| Identity Service + employee-qr-web | `identity-service/` (web tĩnh ở `src/main/resources/static/`) |
| Kiosk Agent | `kiosk-agent/` (luật QR ở `kiosk/qr/`) |
| Attendance Service | `attendance-service/` |
| Load test, chaos | `load-test/`, `infra/chaos.ps1`, `infra/chaos.sh` |
| ADR | `docs/adr/` |

### 3.3 Work assignment view (module → người phụ trách)

| Module | Phụ trách theo kế hoạch |
|---|---|
| Tích hợp, docker-compose, CI, view | Châu |
| identity-service (đăng nhập, thiết bị) | Phú |
| Giao thức QR, validator, employee-qr-web | Hưng |
| kiosk-agent (AccessService, SQLite, simulator, recovery, webcam) | Nam |
| Đồng bộ, attendance-service | Dũng |
| Load test, chaos, kiểm thử | Vũ |
| audit-lib, RBAC, ADR, SOLID | Anh |

> Ghi chú: cột này là phân công theo kế hoạch. Nhóm cần cập nhật theo người thực sự viết từng phần trước khi nộp
> (xem `git log` của từng thư mục).
