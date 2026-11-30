package com.tmc.attendance.kiosk.qr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.Direction;
import com.tmc.attendance.contracts.QrToken;
import com.tmc.attendance.contracts.QrTokenSigner;
import com.tmc.attendance.contracts.ValidationResult;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Kiểm validator thật bằng khóa EC thật và các cài đặt giả của interface lưu trữ (không cần Spring hay SQLite). */
class SignedQrValidatorTest {

    private static final Instant NOW = Instant.parse("2026-11-30T08:00:00Z");
    private static final QrPolicyProperties POLICY =
            new QrPolicyProperties(Duration.ofSeconds(15), Duration.ofSeconds(3), Duration.ofHours(24));

    private KeyPair phone;
    private FakeDirectory directory;
    private final Set<String> usedNonces = new HashSet<>();
    private final Map<String, Direction> presence = new HashMap<>();
    private SignedQrValidator validator;

    @BeforeEach
    void setUp() throws Exception {
        phone = newKeyPair();
        directory = new FakeDirectory(NOW.minusSeconds(60));
        directory.keys.put("dev-1", new TrustedDeviceKey("dev-1", "E0001", phone.getPublic()));
        INonceRegistry nonces = (nonce, deviceId, now) -> usedNonces.add(nonce);
        IPresenceTracker tracker = employeeId -> Optional.ofNullable(presence.get(employeeId));
        validator = new SignedQrValidator(directory, List.of(
                new FreshnessRule(POLICY),
                new DeviceSignatureRule(),
                new AntiPassbackRule(tracker),
                new NonceReplayRule(nonces)), POLICY);
    }

    @Test
    void acceptsFreshTokenSignedByRegisteredDevice() {
        ValidationResult result = validator.validate(sign(phone, "dev-1", NOW.minusSeconds(5)), Direction.IN, NOW);

        assertTrue(result.valid(), result.reason());
        assertEquals("E0001", result.employeeId());
        assertEquals("dev-1", result.deviceId());
    }

    @Test
    void rejectsScreenshotOlderThanTtlPlusSkew() {
        ValidationResult result = validator.validate(sign(phone, "dev-1", NOW.minusSeconds(20)), Direction.IN, NOW);

        assertFalse(result.valid());
        assertTrue(result.reason().contains("hết hạn"));
    }

    @Test
    void rejectsSameTokenScannedTwice() {
        String token = sign(phone, "dev-1", NOW.minusSeconds(1));

        assertTrue(validator.validate(token, Direction.IN, NOW).valid());
        presence.clear(); // bỏ anti-passback để kiểm riêng luật nonce
        ValidationResult second = validator.validate(token, Direction.IN, NOW.plusSeconds(1));

        assertFalse(second.valid());
        assertTrue(second.reason().contains("đã được dùng"));
    }

    @Test
    void rejectsTokenSignedByAnotherPhone() throws Exception {
        KeyPair attacker = newKeyPair();

        ValidationResult result = validator.validate(sign(attacker, "dev-1", NOW), Direction.IN, NOW);

        assertFalse(result.valid());
        assertTrue(result.reason().contains("Chữ ký"));
    }

    @Test
    void rejectsUnknownOrRevokedDevice() {
        ValidationResult result = validator.validate(sign(phone, "dev-unknown", NOW), Direction.IN, NOW);

        assertFalse(result.valid());
        assertTrue(result.reason().contains("chưa đăng ký"));
    }

    @Test
    void antiPassbackBlocksSecondInWithoutOut() {
        presence.put("E0001", Direction.IN);

        assertFalse(validator.validate(sign(phone, "dev-1", NOW), Direction.IN, NOW).valid());
        assertTrue(validator.validate(sign(phone, "dev-1", NOW), Direction.OUT, NOW).valid());
    }

    @Test
    void rejectedTokenDoesNotBurnNonce() {
        presence.put("E0001", Direction.IN);
        String token = sign(phone, "dev-1", NOW);

        assertFalse(validator.validate(token, Direction.IN, NOW).valid());
        assertTrue(validator.validate(token, Direction.OUT, NOW).valid());
    }

    @Test
    void stopsOpeningGateWhenKeyListIsTooOld() {
        directory.lastSync = NOW.minus(Duration.ofHours(25));

        ValidationResult result = validator.validate(sign(phone, "dev-1", NOW), Direction.IN, NOW);

        assertFalse(result.valid());
        assertTrue(result.reason().contains("mất đồng bộ"));
    }

    @Test
    void rejectsMalformedToken() {
        assertFalse(validator.validate("EMP:E0001", Direction.IN, NOW).valid());
        assertFalse(validator.validate("v2.dev-1.1.n.sig", Direction.IN, NOW).valid());
        assertFalse(validator.validate(null, Direction.IN, NOW).valid());
    }

    private static String sign(KeyPair keys, String deviceId, Instant issuedAt) {
        QrToken token = QrTokenSigner.sign(keys.getPrivate(), deviceId, issuedAt.getEpochSecond(),
                QrTokenSigner.randomNonce());
        return token.encode();
    }

    private static KeyPair newKeyPair() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        return gen.generateKeyPair();
    }

    private static final class FakeDirectory implements IDeviceKeyDirectory {
        final Map<String, TrustedDeviceKey> keys = new HashMap<>();
        Instant lastSync;

        FakeDirectory(Instant lastSync) {
            this.lastSync = lastSync;
        }

        @Override
        public Optional<TrustedDeviceKey> find(String deviceId) {
            return Optional.ofNullable(keys.get(deviceId));
        }

        @Override
        public Optional<Instant> lastSyncedAt() {
            return Optional.ofNullable(lastSync);
        }

        @Override
        public int size() {
            return keys.size();
        }
    }
}
