package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.DeviceKey;
import java.util.List;

/**
 * Nguồn danh sách khóa thiết bị. M2: identity-service qua HTTP.
 * Theo thiết kế ADR-09, nguồn này sẽ là Site Edge Node trong LAN nhà máy mà không phải sửa kiosk (DIP).
 */
public interface IDeviceKeySource {

    /** @throws RuntimeException khi không tải được (mất mạng, lỗi xác thực...). */
    List<DeviceKey> fetchActiveKeys();
}
