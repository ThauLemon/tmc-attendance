package com.tmc.attendance.kiosk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.AttendanceStatus;
import com.tmc.attendance.contracts.Direction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Kiểm SQLite thật: trạng thái đổi sau khi đã đồng bộ phải được gửi lại (ADR-10 + store-and-forward). */
class SqliteAttendanceStoreTest {

    @TempDir
    Path dir;

    private SqliteAttendanceStore store;
    private SingleConnectionDataSource ds;

    @AfterEach
    void closeConnection() {
        ds.destroy(); // Windows không xóa được file SQLite còn mở
    }

    @BeforeEach
    void setUp() throws Exception {
        Path db = Files.createFile(dir.resolve("kiosk.db"));
        ds = new SingleConnectionDataSource("jdbc:sqlite:" + db, true);
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(ds);
        store = new SqliteAttendanceStore(new JdbcTemplate(ds));
    }

    @Test
    void resolvedVerificationIsResentAfterEarlierSync() {
        store.saveBeforeOpen(event(AttendanceStatus.PENDING));
        store.updateStatus("tx-1", AttendanceStatus.PENDING_VERIFICATION);
        AttendanceEvent sent = store.findUnsynced(10).get(0);
        store.markSynced(sent);
        assertTrue(store.findUnsynced(10).isEmpty());

        store.updateStatus("tx-1", AttendanceStatus.CONFIRMED);

        assertEquals(AttendanceStatus.CONFIRMED, store.findUnsynced(10).get(0).status());
    }

    @Test
    void statusChangedWhilePublishingIsNotMarkedSynced() {
        store.saveBeforeOpen(event(AttendanceStatus.PENDING));
        store.updateStatus("tx-1", AttendanceStatus.PENDING_VERIFICATION);
        AttendanceEvent sent = store.findUnsynced(10).get(0);

        store.updateStatus("tx-1", AttendanceStatus.CONFIRMED); // bảo vệ kết luận đúng lúc đang gửi
        store.markSynced(sent);

        assertEquals(1, store.findUnsynced(10).size());
    }

    @Test
    void pendingRecordsAreNeverSynced() {
        store.saveBeforeOpen(event(AttendanceStatus.PENDING));

        assertTrue(store.findUnsynced(10).isEmpty());
    }

    private static AttendanceEvent event(AttendanceStatus status) {
        return new AttendanceEvent("tx-1", "E0001", "dev-1", "kiosk-1", "site-01", Direction.IN,
                Instant.parse("2026-11-30T08:00:00Z"), status, "nonce-1");
    }
}
