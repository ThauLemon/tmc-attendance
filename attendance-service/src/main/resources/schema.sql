CREATE SCHEMA IF NOT EXISTS attendance;

CREATE TABLE IF NOT EXISTS attendance.attendance_record (
    transaction_id VARCHAR(64)  PRIMARY KEY,
    employee_id    VARCHAR(64)  NOT NULL,
    device_id      VARCHAR(128),
    kiosk_id       VARCHAR(64)  NOT NULL,
    site_id        VARCHAR(64)  NOT NULL,
    direction      VARCHAR(8)   NOT NULL,
    scanned_at     TIMESTAMPTZ  NOT NULL,
    status         VARCHAR(32)  NOT NULL,
    nonce          VARCHAR(128),
    flagged        BOOLEAN      NOT NULL DEFAULT FALSE,
    flag_reason    VARCHAR(255),
    received_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

ALTER TABLE attendance.attendance_record ADD COLUMN IF NOT EXISTS flagged BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE attendance.attendance_record ADD COLUMN IF NOT EXISTS flag_reason VARCHAR(255);

CREATE INDEX IF NOT EXISTS idx_attendance_record_employee ON attendance.attendance_record (employee_id, scanned_at);
CREATE INDEX IF NOT EXISTS idx_attendance_record_nonce ON attendance.attendance_record (nonce) WHERE nonce IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_attendance_record_flagged ON attendance.attendance_record (flagged, received_at DESC) WHERE flagged = TRUE;
