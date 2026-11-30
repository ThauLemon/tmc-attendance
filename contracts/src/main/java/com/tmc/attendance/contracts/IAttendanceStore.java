package com.tmc.attendance.contracts;

import java.util.List;

/** Lưu trữ cục bộ tại kiosk (SQLite). Cài đặt: Nam. */
public interface IAttendanceStore {

    /** Ghi bản ghi PENDING trước khi mở cổng. Phải bền (đã commit) khi hàm trả về. */
    void saveBeforeOpen(AttendanceEvent event);

    /**
     * Đổi trạng thái. Nếu bản ghi đã đồng bộ thì phải được đánh dấu chưa đồng bộ lại, để trạng thái mới
     * (ví dụ bảo vệ kết luận PENDING_VERIFICATION → CONFIRMED, ADR-10) cũng lên tới trung tâm.
     */
    void updateStatus(String transactionId, AttendanceStatus status);

    List<AttendanceEvent> findByStatus(AttendanceStatus status);

    /** Các bản ghi đã có kết quả cuối (không còn PENDING) nhưng chưa được broker xác nhận. */
    List<AttendanceEvent> findUnsynced(int limit);

    void markSynced(String transactionId);

    /**
     * Đánh dấu đã đồng bộ chỉ khi trạng thái chưa đổi kể từ lúc gửi. Nếu trạng thái đổi giữa chừng thì bản ghi
     * vẫn chưa đồng bộ và được gửi lại ở lượt sau. Cài đặt mặc định giữ hành vi cũ.
     */
    default void markSynced(AttendanceEvent published) {
        markSynced(published.transactionId());
    }
}
