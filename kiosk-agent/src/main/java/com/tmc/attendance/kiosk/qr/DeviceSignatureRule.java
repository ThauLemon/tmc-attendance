package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.QrTokenSigner;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Chữ ký phải khớp khóa công khai của chính thiết bị ghi trong token. Copy QR sang máy khác vô dụng vì
 * máy đó không có khóa riêng (khóa non-extractable trong trình duyệt) để ký token mới (Issue 2).
 */
@Component
@Order(20)
public class DeviceSignatureRule implements QrValidationRule {

    @Override
    public Optional<String> check(QrScanContext ctx) {
        return QrTokenSigner.verify(ctx.device().publicKey(), ctx.token())
                ? Optional.empty()
                : Optional.of("Chữ ký QR không hợp lệ");
    }
}
