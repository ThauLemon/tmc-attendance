package com.tmc.attendance.kiosk.qr;

import java.time.Instant;

/** Nonce dùng một lần tại kiosk. Trong thiết kế ADR-09, Site Edge Node giữ danh sách chung cho cả nhà máy. */
public interface INonceRegistry {

    /** Ghi nhận nonce một cách nguyên tử. @return false nếu nonce đã được dùng trước đó. */
    boolean markUsed(String nonce, String deviceId, Instant now);
}
