package com.tmc.attendance.identity.device;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Kiểm khóa công khai điện thoại gửi lên: phải là EC P-256 dạng SPKI (WebCrypto exportKey("spki")).
 * Nhận khóa sai ở đây thì kiosk sẽ không bao giờ verify được QR của thiết bị đó.
 */
final class DevicePublicKeys {

    private static final int P256_FIELD_BITS = 256;

    private DevicePublicKeys() {
    }

    static ECPublicKey parseP256(String spkiBase64) {
        if (spkiBase64 == null || spkiBase64.isBlank()) {
            throw new IllegalArgumentException("Thiếu khóa công khai của thiết bị");
        }
        PublicKey key;
        try {
            byte[] der = Base64.getDecoder().decode(spkiBase64.trim());
            key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Khóa công khai không đúng định dạng SPKI base64 của EC", e);
        }
        if (!(key instanceof ECPublicKey ec) || ec.getParams().getCurve().getField().getFieldSize() != P256_FIELD_BITS) {
            throw new IllegalArgumentException("Khóa thiết bị phải là EC P-256");
        }
        return ec;
    }
}
