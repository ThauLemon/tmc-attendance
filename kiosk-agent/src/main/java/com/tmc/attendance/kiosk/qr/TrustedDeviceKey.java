package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.DeviceKey;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Khóa công khai đã parse sẵn của một thiết bị ACTIVE, để lượt quét chỉ còn một phép verify chữ ký. */
public record TrustedDeviceKey(String deviceId, String employeeId, PublicKey publicKey) {

    public static TrustedDeviceKey from(DeviceKey key) {
        return new TrustedDeviceKey(key.deviceId(), key.employeeId(), parse(key.publicKeySpkiBase64()));
    }

    static PublicKey parse(String spkiBase64) {
        try {
            return KeyFactory.getInstance("EC")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(spkiBase64)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Khóa thiết bị không hợp lệ", e);
        }
    }
}
