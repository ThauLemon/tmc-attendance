package com.tmc.attendance.identity.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.audit.rbac.HmacAccessTokenService;
import com.tmc.attendance.audit.rbac.Role;
import com.tmc.attendance.contracts.AuditRecord;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T08:00:00Z");

    private final PasswordHasher hasher = new PasswordHasher();
    private final HmacAccessTokenService tokens = new HmacAccessTokenService("test-secret-at-least-16");
    private final List<AuditRecord> audit = new ArrayList<>();
    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final AuthService service = new AuthService(accounts, tokens, audit::add,
            Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofHours(8));

    @Test
    void correctPinIssuesTokenWithRole() {
        accounts.insertIfAbsent(List.of(new Account("E0001", hasher.hash("123456"), Role.EMPLOYEE, "E0001", "A", true)));

        AuthService.LoginResult result = service.login("E0001", "123456").orElseThrow();

        assertEquals(Role.EMPLOYEE, tokens.verify(result.token(), NOW).orElseThrow().role());
        assertEquals("LOGIN_SUCCESS", audit.get(0).action());
    }

    @Test
    void wrongPinOrInactiveAccountIsRejectedAndAudited() {
        accounts.insertIfAbsent(List.of(
                new Account("E0001", hasher.hash("123456"), Role.EMPLOYEE, "E0001", "A", true),
                new Account("E0002", hasher.hash("123456"), Role.EMPLOYEE, "E0002", "B", false)));

        assertTrue(service.login("E0001", "000000").isEmpty());
        assertTrue(service.login("E0002", "123456").isEmpty());
        assertTrue(service.login("nobody", "x").isEmpty());
        assertEquals(3, audit.stream().filter(a -> a.action().equals("LOGIN_FAILED")).count());
    }

    @Test
    void hasherUsesRandomSalt() {
        String a = hasher.hash("123456");
        String b = hasher.hash("123456");
        assertFalse(a.equals(b));
        assertTrue(hasher.matches("123456", a));
        assertFalse(hasher.matches("123457", a));
    }

    static final class InMemoryAccounts implements IAccountRepository {
        private final Map<String, Account> store = new HashMap<>();

        @Override
        public Optional<Account> findByUsername(String username) {
            return Optional.ofNullable(store.get(username));
        }

        @Override
        public void insertIfAbsent(List<Account> list) {
            list.forEach(a -> store.putIfAbsent(a.username(), a));
        }

        @Override
        public long count() {
            return store.size();
        }
    }
}
