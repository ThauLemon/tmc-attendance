package com.tmc.attendance.identity.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.DeviceKey;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DeviceRegistrationServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-30T08:00:00Z"), ZoneOffset.UTC);

    private final InMemoryDevices devices = new InMemoryDevices();
    private final List<AuditRecord> audit = new ArrayList<>();
    private final DeviceRegistrationService service = new DeviceRegistrationService(devices, audit::add, CLOCK);

    @Test
    void registersDeviceAndPublishesItsKeyToKiosks() throws Exception {
        Device device = service.register("E0001", p256Spki(), "iPhone");

        List<DeviceKey> keys = service.activeDeviceKeys();
        assertEquals(1, keys.size());
        assertEquals(device.deviceId(), keys.get(0).deviceId());
        assertEquals("E0001", keys.get(0).employeeId());
        assertEquals("DEVICE_REGISTERED", audit.get(0).action());
    }

    @Test
    void registeringNewDeviceRevokesPreviousOne() throws Exception {
        Device first = service.register("E0001", p256Spki(), "máy cũ");
        Device second = service.register("E0001", p256Spki(), "máy mới");

        assertEquals(DeviceStatus.REVOKED, devices.findById(first.deviceId()).orElseThrow().status());
        assertEquals(List.of(second.deviceId()),
                service.activeDeviceKeys().stream().map(DeviceKey::deviceId).toList());
        assertTrue(audit.stream().anyMatch(a -> a.action().equals("DEVICE_REVOKED")));
    }

    @Test
    void revokedDeviceDisappearsFromKioskList() throws Exception {
        Device device = service.register("E0002", p256Spki(), null);

        service.revoke("guard01", device.deviceId(), "mất điện thoại");

        assertTrue(service.activeDeviceKeys().isEmpty());
        AuditRecord last = audit.get(audit.size() - 1);
        assertEquals("guard01", last.actor());
        assertEquals("DEVICE_REVOKED", last.action());
    }

    @Test
    void rejectsKeysThatAreNotP256() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        String rsaSpki = Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPublic().getEncoded());

        assertThrows(IllegalArgumentException.class, () -> service.register("E0003", rsaSpki, null));
        assertThrows(IllegalArgumentException.class, () -> service.register("E0003", "not-base64!", null));
        assertTrue(devices.store.isEmpty());
    }

    static String p256Spki() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        return Base64.getEncoder().encodeToString(gen.generateKeyPair().getPublic().getEncoded());
    }

    static final class InMemoryDevices implements IDeviceRepository {
        final Map<String, Device> store = new LinkedHashMap<>();

        @Override
        public void save(Device device) {
            store.put(device.deviceId(), device);
        }

        @Override
        public Optional<Device> findById(String deviceId) {
            return Optional.ofNullable(store.get(deviceId));
        }

        @Override
        public List<Device> findByEmployee(String employeeId) {
            return store.values().stream().filter(d -> d.employeeId().equals(employeeId)).toList();
        }

        @Override
        public List<Device> findActive() {
            return store.values().stream().filter(Device::active).toList();
        }

        @Override
        public boolean revoke(String deviceId, Instant revokedAt) {
            Device d = store.get(deviceId);
            if (d == null || !d.active()) {
                return false;
            }
            store.put(deviceId, new Device(d.deviceId(), d.employeeId(), d.deviceName(), d.publicKeySpkiBase64(),
                    DeviceStatus.REVOKED, d.registeredAt(), revokedAt));
            return true;
        }
    }
}
