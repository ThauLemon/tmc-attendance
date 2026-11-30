package com.tmc.attendance.kiosk.qr;

import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Nonce dùng một lần. Chạy sau cùng vì luật này ghi nhận nonce: chỉ đánh dấu khi mọi luật khác đã cho qua.
 * Hai kiosk mất WAN không biết nonce của nhau, nên cùng một QR có thể qua ở kiosk thứ hai; trường hợp này
 * bị attendance-service gắn cờ DUPLICATE_QR_NONCE khi đồng bộ (đánh đổi đã chọn ở ADR-09).
 */
@Component
@Order(40)
public class NonceReplayRule implements QrValidationRule {

    private final INonceRegistry nonces;

    public NonceReplayRule(INonceRegistry nonces) {
        this.nonces = nonces;
    }

    @Override
    public Optional<String> check(QrScanContext ctx) {
        return nonces.markUsed(ctx.token().nonce(), ctx.device().deviceId(), ctx.now())
                ? Optional.empty()
                : Optional.of("QR này đã được dùng, hãy chờ mã mới");
    }
}
