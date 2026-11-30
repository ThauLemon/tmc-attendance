package com.tmc.attendance.audit.rbac;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Access token ký HMAC-SHA256 bằng khóa bí mật dùng chung giữa các service (biến môi trường TMC_AUTH_SECRET).
 *
 * <pre>
 * base64url("v1|subject|ROLE|expEpochSeconds") + "." + base64url(HMAC-SHA256)
 * </pre>
 *
 * Đây là RBAC tối thiểu cho M2. Bản triển khai thật nên thay bằng OIDC/JWT do IdP của công ty cấp;
 * nhờ ITokenVerifier, đổi cách cài đặt không phải sửa controller hay interceptor (DIP).
 */
public final class HmacAccessTokenService implements ITokenIssuer, ITokenVerifier {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String VERSION = "v1";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final SecretKeySpec key;

    public HmacAccessTokenService(String secret) {
        if (secret == null || secret.length() < 16) {
            throw new IllegalArgumentException("Khóa bí mật cần ít nhất 16 ký tự");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    @Override
    public String issue(AuthPrincipal principal, Instant now, Duration ttl) {
        long expiresAt = now.plus(ttl).getEpochSecond();
        String payload = String.join("|", VERSION, principal.subject(), principal.role().name(), Long.toString(expiresAt));
        String encodedPayload = ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encodedPayload + "." + ENCODER.encodeToString(mac(encodedPayload));
    }

    @Override
    public Optional<AuthPrincipal> verify(String token, Instant now) {
        if (token == null) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot != token.lastIndexOf('.')) {
            return Optional.empty();
        }
        String encodedPayload = token.substring(0, dot);
        try {
            byte[] signature = DECODER.decode(token.substring(dot + 1));
            if (!MessageDigest.isEqual(signature, mac(encodedPayload))) {
                return Optional.empty();
            }
            String[] parts = new String(DECODER.decode(encodedPayload), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 4 || !VERSION.equals(parts[0])) {
                return Optional.empty();
            }
            if (now.getEpochSecond() >= Long.parseLong(parts[3])) {
                return Optional.empty();
            }
            return Optional.of(new AuthPrincipal(parts[1], Role.valueOf(parts[2])));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private byte[] mac(String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Không tính được HMAC", e);
        }
    }
}
