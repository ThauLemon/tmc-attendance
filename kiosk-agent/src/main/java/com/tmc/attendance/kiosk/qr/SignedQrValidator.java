package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.Direction;
import com.tmc.attendance.contracts.IQrValidator;
import com.tmc.attendance.contracts.QrToken;
import com.tmc.attendance.contracts.ValidationResult;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Validator thật cho QR gắn thiết bị (ADR-08), thay StubQrValidator của skeleton.
 *
 * <ol>
 *   <li>Parse token theo định dạng trong contracts/QrToken.</li>
 *   <li>Từ chối nếu danh sách khóa quá cũ (kiosk mất đồng bộ lâu hơn kiosk.qr.max-key-list-age).</li>
 *   <li>Tra khóa theo deviceId trong danh sách đã đồng bộ (không gọi mạng).</li>
 *   <li>Chạy các QrValidationRule: hạn dùng → chữ ký → anti-passback → nonce.</li>
 * </ol>
 *
 * Mọi bước đều chạy cục bộ trên kiosk, nên mất WAN không làm chậm cổng (NFR-01, Issue 1).
 */
@Component
public class SignedQrValidator implements IQrValidator {

    private final IDeviceKeyDirectory directory;
    private final List<QrValidationRule> rules;
    private final QrPolicyProperties policy;

    /** Spring truyền các rule theo thứ tự @Order. */
    public SignedQrValidator(IDeviceKeyDirectory directory, List<QrValidationRule> rules, QrPolicyProperties policy) {
        this.directory = directory;
        this.rules = List.copyOf(rules);
        this.policy = policy;
    }

    @Override
    public ValidationResult validate(String rawToken, Direction direction, Instant now) {
        QrToken token;
        try {
            token = QrToken.parse(rawToken);
        } catch (IllegalArgumentException e) {
            return ValidationResult.reject("QR không đúng định dạng");
        }
        if (!QrToken.CURRENT_VERSION.equals(token.version())) {
            return ValidationResult.reject("Phiên bản QR không được hỗ trợ: " + token.version());
        }

        Optional<Instant> synced = directory.lastSyncedAt();
        if (synced.isPresent() && Duration.between(synced.get(), now).compareTo(policy.maxKeyListAge()) > 0) {
            return ValidationResult.reject("Kiosk mất đồng bộ danh sách thiết bị quá lâu, mời gặp bảo vệ");
        }

        Optional<TrustedDeviceKey> device = directory.find(token.deviceId());
        if (device.isEmpty()) {
            return ValidationResult.reject("Thiết bị chưa đăng ký hoặc đã bị thu hồi");
        }

        QrScanContext context = new QrScanContext(token, device.get(), direction, now);
        for (QrValidationRule rule : rules) {
            Optional<String> rejection = rule.check(context);
            if (rejection.isPresent()) {
                return ValidationResult.reject(rejection.get());
            }
        }
        return ValidationResult.accept(device.get().employeeId(), device.get().deviceId(), token.nonce());
    }
}
