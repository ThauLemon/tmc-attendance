package com.tmc.attendance.kiosk.qr;

import java.util.Optional;

/**
 * Một luật kiểm QR. SignedQrValidator chạy lần lượt các luật theo @Order và dừng ở luật đầu tiên từ chối.
 * Thêm luật mới (ví dụ chặn theo ca làm việc) là thêm một lớp, không sửa validator (OCP).
 */
public interface QrValidationRule {

    /** @return lý do từ chối, hoặc rỗng nếu lượt quét qua được luật này. */
    Optional<String> check(QrScanContext context);
}
