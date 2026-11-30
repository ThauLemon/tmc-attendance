package com.tmc.attendance.identity.account;

import com.tmc.attendance.audit.rbac.AuthPrincipal;
import com.tmc.attendance.audit.rbac.ITokenIssuer;
import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Đăng nhập và cấp access token. Mọi lần đăng nhập, thành công hay thất bại, đều được ghi audit. */
@Service
public class AuthService {

    public record LoginResult(String token, String subject, String role, Instant expiresAt) {
    }

    private final IAccountRepository accounts;
    private final PasswordHasher hasher;
    private final ITokenIssuer tokens;
    private final IAuditWriter audit;
    private final Clock clock;
    private final Duration tokenTtl;

    public AuthService(IAccountRepository accounts, ITokenIssuer tokens, IAuditWriter audit, Clock clock,
                       @Value("${identity.token-ttl:8h}") Duration tokenTtl) {
        this.accounts = accounts;
        this.hasher = new PasswordHasher();
        this.tokens = tokens;
        this.audit = audit;
        this.clock = clock;
        this.tokenTtl = tokenTtl;
    }

    public Optional<LoginResult> login(String username, String password) {
        Instant now = clock.instant();
        String user = username == null ? "" : username.trim();
        Optional<Account> account = accounts.findByUsername(user)
                .filter(Account::active)
                .filter(a -> hasher.matches(password, a.passwordHash()));
        if (account.isEmpty()) {
            audit.write(new AuditRecord(now, user.isEmpty() ? "anonymous" : user, "LOGIN_FAILED", "identity", null));
            return Optional.empty();
        }
        Account a = account.get();
        String token = tokens.issue(new AuthPrincipal(a.username(), a.role()), now, tokenTtl);
        audit.write(new AuditRecord(now, a.username(), "LOGIN_SUCCESS", "identity", "role=" + a.role()));
        return Optional.of(new LoginResult(token, a.username(), a.role().name(), now.plus(tokenTtl)));
    }
}
