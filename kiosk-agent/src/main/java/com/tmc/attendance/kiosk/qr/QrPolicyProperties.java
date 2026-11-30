package com.tmc.attendance.kiosk.qr;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Tham số kiểm QR (ADR-08), khóa {@code kiosk.qr.*}.
 *
 * @param ttl            chu kỳ đổi QR trên điện thoại; token cũ hơn ttl + clockSkew bị từ chối
 * @param clockSkew      sai lệch đồng hồ cho phép giữa điện thoại và kiosk (cả hai đồng bộ NTP)
 * @param maxKeyListAge  kiosk mất đồng bộ danh sách khóa lâu hơn mức này thì ngừng tự mở cổng,
 *                       vì thiết bị vừa bị thu hồi vẫn còn hiệu lực trên kiosk này
 */
@ConfigurationProperties(prefix = "kiosk.qr")
public record QrPolicyProperties(
        @DefaultValue("15s") Duration ttl,
        @DefaultValue("3s") Duration clockSkew,
        @DefaultValue("24h") Duration maxKeyListAge) {
}
