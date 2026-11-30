package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.DeviceKey;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Định kỳ tải danh sách khóa thiết bị. Mất mạng thì giữ danh sách cũ: cổng vẫn mở được (Issue 1),
 * đổi lại thiết bị vừa bị thu hồi chưa hết hiệu lực trên kiosk này cho tới khi đồng bộ lại
 * (giới hạn bằng kiosk.qr.max-key-list-age).
 */
@Component
public class DeviceKeySyncJob {

    private static final Logger log = LoggerFactory.getLogger(DeviceKeySyncJob.class);

    private final IDeviceKeySource source;
    private final SqliteDeviceKeyDirectory directory;
    private final Clock clock;

    public DeviceKeySyncJob(IDeviceKeySource source, SqliteDeviceKeyDirectory directory, Clock clock) {
        this.source = source;
        this.directory = directory;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${kiosk.identity.initial-delay-ms:2000}",
            fixedDelayString = "${kiosk.identity.sync-interval-ms:30000}")
    public void scheduledSync() {
        syncNow();
    }

    /** @return true nếu tải và lưu thành công. */
    public synchronized boolean syncNow() {
        try {
            List<DeviceKey> keys = source.fetchActiveKeys();
            int before = directory.size();
            directory.replaceAll(keys, clock.instant());
            if (before != directory.size()) {
                log.info("Danh sách khóa thiết bị: {} → {} thiết bị", before, directory.size());
            }
            return true;
        } catch (RuntimeException e) {
            log.warn("Không tải được danh sách khóa thiết bị, giữ bản cũ ({} thiết bị): {}",
                    directory.size(), e.getMessage());
            return false;
        }
    }
}
