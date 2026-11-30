package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.audit.rbac.AuthPrincipal;
import com.tmc.attendance.audit.rbac.ITokenIssuer;
import com.tmc.attendance.audit.rbac.Role;
import com.tmc.attendance.contracts.DeviceKey;
import com.tmc.attendance.kiosk.KioskProperties;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Tải danh sách khóa từ identity-service bằng token máy (vai trò KIOSK). */
@Component
public class IdentityServiceDeviceKeySource implements IDeviceKeySource {

    private static final Duration MACHINE_TOKEN_TTL = Duration.ofMinutes(5);

    private final RestClient client;
    private final ITokenIssuer tokens;
    private final KioskProperties kiosk;
    private final Clock clock;

    public IdentityServiceDeviceKeySource(IdentityClientProperties properties, ITokenIssuer tokens,
                                          KioskProperties kiosk, Clock clock) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        this.client = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
        this.tokens = tokens;
        this.kiosk = kiosk;
        this.clock = clock;
    }

    @Override
    public List<DeviceKey> fetchActiveKeys() {
        String token = tokens.issue(new AuthPrincipal(kiosk.kioskId(), Role.KIOSK), clock.instant(), MACHINE_TOKEN_TTL);
        List<DeviceKey> keys = client.get()
                .uri("/api/device-keys")
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .body(new ParameterizedTypeReference<List<DeviceKey>>() { });
        return keys == null ? List.of() : keys;
    }
}
