package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.Direction;
import com.tmc.attendance.contracts.QrToken;
import java.time.Instant;

/** Dữ liệu một lượt quét đã parse và đã tìm thấy thiết bị, truyền qua chuỗi QrValidationRule. */
public record QrScanContext(QrToken token, TrustedDeviceKey device, Direction direction, Instant now) {
}
