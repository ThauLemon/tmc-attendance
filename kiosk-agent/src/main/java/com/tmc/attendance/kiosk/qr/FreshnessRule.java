package com.tmc.attendance.kiosk.qr;

import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Token chỉ hợp lệ trong ttl + clockSkew giây: ảnh chụp màn hình để lâu sẽ bị từ chối (Issue 2). */
@Component
@Order(10)
public class FreshnessRule implements QrValidationRule {

    private final QrPolicyProperties policy;

    public FreshnessRule(QrPolicyProperties policy) {
        this.policy = policy;
    }

    @Override
    public Optional<String> check(QrScanContext ctx) {
        long ageSeconds = ctx.now().getEpochSecond() - ctx.token().issuedAtEpochSeconds();
        long skew = policy.clockSkew().toSeconds();
        if (ageSeconds > policy.ttl().toSeconds() + skew) {
            return Optional.of("QR đã hết hạn (" + ageSeconds + " giây), hãy mở lại ứng dụng");
        }
        if (ageSeconds < -skew) {
            return Optional.of("Đồng hồ điện thoại lệch quá nhiều, hãy bật giờ tự động");
        }
        return Optional.empty();
    }
}
