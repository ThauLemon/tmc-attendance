-- Bảng audit chỉ ghi thêm (mẫu cho PostgreSQL). Mỗi service tạo bảng này trong schema riêng của mình,
-- ví dụ identity.audit_log, attendance.audit_log (xem schema.sql của từng service).
-- Môi trường thật: cấp cho user của service chỉ quyền INSERT và SELECT trên bảng này, không UPDATE/DELETE:
--   REVOKE UPDATE, DELETE, TRUNCATE ON identity.audit_log FROM tmc;
CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMPTZ  NOT NULL,
    actor       VARCHAR(100) NOT NULL,
    action      VARCHAR(100) NOT NULL,
    target      VARCHAR(200),
    detail      TEXT
);
