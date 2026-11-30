package com.tmc.attendance.kiosk.qr;

import java.time.Instant;
import java.util.Optional;

/** Tra khóa thiết bị tại kiosk, không gọi mạng. Cài đặt: SqliteDeviceKeyDirectory. */
public interface IDeviceKeyDirectory {

    Optional<TrustedDeviceKey> find(String deviceId);

    /** Lần cuối tải danh sách khóa thành công; rỗng nếu kiosk chưa từng đồng bộ. */
    Optional<Instant> lastSyncedAt();

    int size();
}
