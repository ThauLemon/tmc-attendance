package com.tmc.attendance.kiosk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.AttendanceStatus;
import com.tmc.attendance.contracts.Direction;
import com.tmc.attendance.contracts.IAttendancePublisher;
import com.tmc.attendance.contracts.IAttendanceStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit test cho AttendanceSyncWorker: store-and-forward, exponential backoff và đếm bản ghi tồn. */
class AttendanceSyncWorkerTest {

    @Test
    void marksSyncedOnlyWhenPublisherConfirmsAndResetsBackoff() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-29T08:00:00Z"));
        FakeStore store = new FakeStore();
        store.addUnsynced(event("tx-1"), event("tx-2"));

        List<String> published = new ArrayList<>();
        IAttendancePublisher publisher = e -> {
            published.add(e.transactionId());
            return true;
        };

        AttendanceSyncWorker worker = new AttendanceSyncWorker(store, publisher, clock);
        worker.syncBatch();

        assertEquals(List.of("tx-1", "tx-2"), published);
        assertTrue(store.unsynced.isEmpty());
        assertEquals(0, worker.getConsecutiveFailures());
        assertEquals(0, worker.getLastPendingCount());
    }

    @Test
    void stopsBatchOnFailureAndAppliesExponentialBackoff() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-29T08:00:00Z"));
        FakeStore store = new FakeStore();
        store.addUnsynced(event("tx-1"), event("tx-2"), event("tx-3"));

        // tx-1 thành công, tx-2 thất bại (mất WAN)
        int[] publishCalls = {0};
        IAttendancePublisher publisher = e -> {
            publishCalls[0]++;
            return "tx-1".equals(e.transactionId());
        };

        AttendanceSyncWorker worker = new AttendanceSyncWorker(store, publisher, clock);
        worker.syncBatch();

        assertEquals(2, publishCalls[0]);
        assertEquals(1, worker.getConsecutiveFailures());
        assertEquals(2, worker.getLastPendingCount());
        assertEquals(List.of("tx-2", "tx-3"), store.unsynced.keySet().stream().toList());
        assertEquals(Instant.parse("2026-11-29T08:00:02Z"), worker.getNextRetryAt());

        // Chưa tới hạn backoff (chỉ mới qua 1 giây) -> không được gọi publisher
        clock.advanceMillis(1000);
        worker.syncBatch();
        assertEquals(2, publishCalls[0]);
        assertEquals(1, worker.getConsecutiveFailures());

        // Qua thêm 1 giây (đủ 2 giây) -> thử lại, vẫn fail -> backoff tăng lên 4 giây
        clock.advanceMillis(1000);
        worker.syncBatch();
        assertEquals(3, publishCalls[0]);
        assertEquals(2, worker.getConsecutiveFailures());
        assertEquals(Instant.parse("2026-11-29T08:00:06Z"), worker.getNextRetryAt());
    }

    private static AttendanceEvent event(String txId) {
        return new AttendanceEvent(
                txId,
                "E001",
                "dev-1",
                "kiosk-1",
                "site-01",
                Direction.IN,
                Instant.parse("2026-11-29T07:59:00Z"),
                AttendanceStatus.CONFIRMED,
                "nonce-1");
    }

    private static final class FakeStore implements IAttendanceStore {
        final Map<String, AttendanceEvent> unsynced = new LinkedHashMap<>();

        void addUnsynced(AttendanceEvent... events) {
            for (AttendanceEvent e : events) {
                unsynced.put(e.transactionId(), e);
            }
        }

        @Override
        public void saveBeforeOpen(AttendanceEvent event) {
            unsynced.put(event.transactionId(), event);
        }

        @Override
        public void updateStatus(String transactionId, AttendanceStatus status) {
            unsynced.computeIfPresent(transactionId, (k, v) -> v.withStatus(status));
        }

        @Override
        public List<AttendanceEvent> findByStatus(AttendanceStatus status) {
            return unsynced.values().stream().filter(e -> e.status() == status).toList();
        }

        @Override
        public List<AttendanceEvent> findUnsynced(int limit) {
            return unsynced.values().stream().limit(limit).toList();
        }

        @Override
        public void markSynced(String transactionId) {
            unsynced.remove(transactionId);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceMillis(long millis) {
            this.current = this.current.plusMillis(millis);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
