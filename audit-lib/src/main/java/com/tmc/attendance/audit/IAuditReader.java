package com.tmc.attendance.audit;

import com.tmc.attendance.contracts.AuditRecord;
import java.util.List;

/**
 * Giao diện chỉ đọc nhật ký kiểm toán (ISP): tách biệt hoàn toàn với {@code IAuditWriter}
 * để service chỉ ghi log không cần quyền {@code SELECT}, còn API tra cứu của HR/ADMIN không có quyền ghi/sửa/xóa.
 */
public interface IAuditReader {

    List<AuditRecord> findRecent(int limit);

    List<AuditRecord> findByActor(String actor, int limit);

    List<AuditRecord> findByAction(String action, int limit);
}
