package com.tmc.attendance.kiosk.qr;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Kết nối tới identity-service để tải danh sách khóa thiết bị, khóa {@code kiosk.identity.*}. */
@ConfigurationProperties(prefix = "kiosk.identity")
public record IdentityClientProperties(
        @DefaultValue("http://localhost:8081") String baseUrl,
        @DefaultValue("3s") Duration timeout) {
}
