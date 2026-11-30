-- Khởi tạo bảng audit_log bất biến (append-only) và phân quyền PostgreSQL theo nguyên tắc đặc quyền tối thiểu.
-- Script này tự động chạy khi container postgres khởi tạo lần đầu qua /docker-entrypoint-initdb.d.

CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMPTZ  NOT NULL,
    actor       VARCHAR(100) NOT NULL,
    action      VARCHAR(100) NOT NULL,
    target      VARCHAR(200),
    detail      TEXT
);

CREATE INDEX IF NOT EXISTS idx_audit_log_occurred_at ON audit_log (occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_log_actor       ON audit_log (actor, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_log_action      ON audit_log (action, occurred_at DESC);

-- Trigger bảo vệ tính bất biến cho bảng audit_log ngay cả khi truy cập bằng tài khoản đặc quyền cao.
CREATE OR REPLACE FUNCTION prevent_audit_log_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'audit_log is append-only: % operation is forbidden', TG_OP;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_log_immutable ON audit_log;
CREATE TRIGGER trg_audit_log_immutable
    BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_log
    FOR EACH STATEMENT
    EXECUTE FUNCTION prevent_audit_log_mutation();

-- Tạo DB role tối thiểu (mật khẩu chỉ dùng cho môi trường dev/demo).
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'audit_writer') THEN
        CREATE ROLE audit_writer LOGIN PASSWORD 'audit_writer_pass';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'audit_reader') THEN
        CREATE ROLE audit_reader LOGIN PASSWORD 'audit_reader_pass';
    END IF;
END
$$;

-- Thu hồi toàn bộ quyền sửa/xóa mặc định.
REVOKE ALL ON TABLE audit_log FROM PUBLIC;
REVOKE ALL ON TABLE audit_log FROM audit_writer;
REVOKE ALL ON TABLE audit_log FROM audit_reader;

-- audit_writer: CHỈ được INSERT (và dùng sequence id), không được SELECT/UPDATE/DELETE/TRUNCATE.
GRANT USAGE ON SCHEMA public TO audit_writer;
GRANT INSERT ON TABLE audit_log TO audit_writer;
GRANT USAGE, SELECT ON SEQUENCE audit_log_id_seq TO audit_writer;

-- audit_reader: CHỈ được SELECT phục vụ tra cứu kiểm toán (HR/ADMIN), không được INSERT/UPDATE/DELETE/TRUNCATE.
GRANT USAGE ON SCHEMA public TO audit_reader;
GRANT SELECT ON TABLE audit_log TO audit_reader;
