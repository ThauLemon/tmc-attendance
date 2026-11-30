package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.Direction;
import java.util.Optional;

/**
 * Trạng thái IN/OUT gần nhất của nhân viên, dùng cho anti-passback.
 * M2: theo dữ liệu của chính kiosk. ADR-09: Site Edge Node giữ trạng thái chung cho mọi cổng của nhà máy.
 */
public interface IPresenceTracker {

    Optional<Direction> lastDirection(String employeeId);
}
