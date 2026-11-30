package com.tmc.attendance.kiosk;

import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint theo dõi trạng thái đồng bộ store-and-forward tại kiosk (Issue 1, NFR-02). */
@RestController
@RequestMapping("/api/sync")
public class SyncStatusController {

    private final AttendanceSyncWorker syncWorker;

    public SyncStatusController(AttendanceSyncWorker syncWorker) {
        this.syncWorker = syncWorker;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Instant nextRetry = syncWorker.getNextRetryAt();
        return Map.of(
                "pendingCount", syncWorker.getLastPendingCount(),
                "consecutiveFailures", syncWorker.getConsecutiveFailures(),
                "nextRetryAt", nextRetry.equals(Instant.EPOCH) ? "ready" : nextRetry.toString());
    }
}
