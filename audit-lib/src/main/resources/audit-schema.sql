-- Bảng nhật ký kiểm toán bất biến (append-only).
-- Chỉ cho phép INSERT (ghi log) và SELECT (tra cứu kiểm toán), nghiêm cấm UPDATE/DELETE/TRUNCATE.
-- Xem thêm infra/postgres-init/01-audit-rbac.sql cho phân quyền role DB và trigger bất biến trên PostgreSQL.
CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    actor       VARCHAR(100) NOT NULL,
    action      VARCHAR(100) NOT NULL,
    target      VARCHAR(200),
    detail      TEXT
);

CREATE INDEX IF NOT EXISTS idx_audit_log_occurred_at ON audit_log (occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_log_actor       ON audit_log (actor, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_log_action      ON audit_log (action, occurred_at DESC);
