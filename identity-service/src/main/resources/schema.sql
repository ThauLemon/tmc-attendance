CREATE SCHEMA IF NOT EXISTS identity;

-- Tài khoản đăng nhập: nhân viên (username = mã nhân viên, mật khẩu = PIN) và nhân sự quản trị.
CREATE TABLE IF NOT EXISTS identity.account (
    username      VARCHAR(64)  PRIMARY KEY,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(32)  NOT NULL,
    employee_id   VARCHAR(64),
    full_name     VARCHAR(200),
    active        BOOLEAN      NOT NULL DEFAULT TRUE
);

-- Thiết bị đã đăng ký (ADR-08). Mỗi nhân viên chỉ có một thiết bị ACTIVE.
CREATE TABLE IF NOT EXISTS identity.device (
    device_id          VARCHAR(64)  PRIMARY KEY,
    employee_id        VARCHAR(64)  NOT NULL,
    device_name        VARCHAR(200),
    public_key_spki    TEXT         NOT NULL,
    status             VARCHAR(16)  NOT NULL,
    registered_at      TIMESTAMPTZ  NOT NULL,
    revoked_at         TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_device_employee ON identity.device (employee_id, status);

-- Nhật ký kiểm toán chỉ ghi thêm (audit-lib).
CREATE TABLE IF NOT EXISTS identity.audit_log (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMPTZ  NOT NULL,
    actor       VARCHAR(100) NOT NULL,
    action      VARCHAR(100) NOT NULL,
    target      VARCHAR(200),
    detail      TEXT
);
