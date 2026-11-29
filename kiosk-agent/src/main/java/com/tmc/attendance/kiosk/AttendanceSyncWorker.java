package com.tmc.attendance.kiosk;

import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.IAttendancePublisher;
import com.tmc.attendance.contracts.IAttendanceStore;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Store-and-forward (ADR-04): định kỳ đẩy bản ghi chưa đồng bộ lên RabbitMQ.
 * Chỉ đánh dấu đã đồng bộ khi broker xác nhận. Mất WAN thì dừng lượt này và áp dụng exponential backoff.
 */
@Component
public class AttendanceSyncWorker {

    private static final Logger log = LoggerFactory.getLogger(AttendanceSyncWorker.class);
    private static final int BATCH_SIZE = 100;
    private static final long BASE_BACKOFF_MS = 2_000L;
    private static final long MAX_BACKOFF_MS = 60_000L;

    private final IAttendanceStore store;
    private final IAttendancePublisher publisher;
    private final Clock clock;
    private final Counter syncedCounter;
    private final Counter failedCounter;

    private int consecutiveFailures = 0;
    private Instant nextRetryAt = Instant.EPOCH;
    private volatile int lastPendingCount = 0;

    @Autowired
    public AttendanceSyncWorker(
            IAttendanceStore store,
            IAttendancePublisher publisher,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        this(store, publisher, Clock.systemUTC(), meterRegistry);
    }

    AttendanceSyncWorker(IAttendanceStore store, IAttendancePublisher publisher, Clock clock) {
        this(store, publisher, clock, null);
    }

    private AttendanceSyncWorker(
            IAttendanceStore store,
            IAttendancePublisher publisher,
            Clock clock,
            MeterRegistry meterRegistry) {
        this.store = store;
        this.publisher = publisher;
        this.clock = clock;
        if (meterRegistry != null) {
            Gauge.builder("kiosk.sync.pending", this, AttendanceSyncWorker::getLastPendingCount)
                    .description("Số bản ghi chấm công đang chờ đồng bộ lên trung tâm")
                    .register(meterRegistry);
            this.syncedCounter = Counter.builder("kiosk.sync.success.total")
                    .description("Tổng số bản ghi đã đồng bộ thành công")
                    .register(meterRegistry);
            this.failedCounter = Counter.builder("kiosk.sync.failure.total")
                    .description("Tổng số lần đồng bộ bị lỗi/mất kết nối")
                    .register(meterRegistry);
        } else {
            this.syncedCounter = null;
            this.failedCounter = null;
        }
    }

    @Scheduled(fixedDelayString = "${kiosk.sync-interval-ms:2000}")
    public void syncBatch() {
        Instant now = clock.instant();
        if (now.isBefore(nextRetryAt)) {
            return;
        }

        List<AttendanceEvent> batch = store.findUnsynced(BATCH_SIZE);
        if (batch.isEmpty()) {
            consecutiveFailures = 0;
            lastPendingCount = 0;
            return;
        }

        int synced = 0;
        boolean failed = false;
        for (AttendanceEvent event : batch) {
            if (!publisher.publish(event)) {
                failed = true;
                log.debug("Chưa gửi được {}, sẽ thử lại sau", event.transactionId());
                break;
            }
            store.markSynced(event.transactionId());
            synced++;
        }

        lastPendingCount = batch.size() - synced;
        if (synced > 0 && syncedCounter != null) {
            syncedCounter.increment(synced);
        }

        if (failed) {
            consecutiveFailures++;
            if (failedCounter != null) {
                failedCounter.increment();
            }
            long delayMs = Math.min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * (1L << Math.min(consecutiveFailures - 1, 10)));
            nextRetryAt = now.plusMillis(delayMs);
            log.warn("Đồng bộ gián đoạn (lỗi liên tiếp: {}), thử lại sau {} ms (còn >= {} bản ghi chờ)",
                    consecutiveFailures, delayMs, lastPendingCount);
        } else {
            consecutiveFailures = 0;
            nextRetryAt = Instant.EPOCH;
            if (synced > 0) {
                log.info("Đã đồng bộ {} bản ghi lên trung tâm", synced);
            }
        }
    }

    public int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public Instant getNextRetryAt() {
        return nextRetryAt;
    }

    public int getLastPendingCount() {
        return lastPendingCount;
    }
}
