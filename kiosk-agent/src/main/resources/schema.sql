PRAGMA journal_mode=WAL;

CREATE TABLE IF NOT EXISTS attendance_event (
    transaction_id TEXT PRIMARY KEY,
    employee_id    TEXT    NOT NULL,
    device_id      TEXT,
    kiosk_id       TEXT    NOT NULL,
    site_id        TEXT    NOT NULL,
    direction      TEXT    NOT NULL,
    scanned_at     TEXT    NOT NULL,
    status         TEXT    NOT NULL,
    nonce          TEXT,
    synced         INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_attendance_event_sync ON attendance_event (synced, status);
CREATE INDEX IF NOT EXISTS idx_attendance_event_employee ON attendance_event (employee_id, scanned_at);

-- Danh sách khóa thiết bị ACTIVE tải từ identity-service (ADR-08). Giữ lại khi kiosk khởi động lại.
CREATE TABLE IF NOT EXISTS device_key (
    device_id       TEXT PRIMARY KEY,
    employee_id     TEXT NOT NULL,
    public_key_spki TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS kiosk_state (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

-- Nonce đã dùng: khóa chính nên INSERT OR IGNORE là nguyên tử.
CREATE TABLE IF NOT EXISTS used_nonce (
    nonce     TEXT PRIMARY KEY,
    device_id TEXT NOT NULL,
    used_at   INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_used_nonce_time ON used_nonce (used_at);

-- Nhật ký kiểm toán tại kiosk (chỉ INSERT): thao tác đối soát của bảo vệ, lượt bị từ chối quyền.
CREATE TABLE IF NOT EXISTS audit_log (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    occurred_at TIMESTAMP NOT NULL,
    actor       TEXT NOT NULL,
    action      TEXT NOT NULL,
    target      TEXT,
    detail      TEXT
);
