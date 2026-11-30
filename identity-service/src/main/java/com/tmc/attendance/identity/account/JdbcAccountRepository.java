package com.tmc.attendance.identity.account;

import com.tmc.attendance.audit.rbac.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccountRepository implements IAccountRepository {

    private final JdbcTemplate jdbc;

    public JdbcAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Account> findByUsername(String username) {
        return jdbc.query("""
                SELECT username, password_hash, role, employee_id, full_name, active
                FROM identity.account WHERE username = ?
                """, (rs, i) -> new Account(
                rs.getString("username"),
                rs.getString("password_hash"),
                Role.valueOf(rs.getString("role")),
                rs.getString("employee_id"),
                rs.getString("full_name"),
                rs.getBoolean("active")), username).stream().findFirst();
    }

    @Override
    public void insertIfAbsent(List<Account> accounts) {
        jdbc.batchUpdate("""
                INSERT INTO identity.account (username, password_hash, role, employee_id, full_name, active)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (username) DO NOTHING
                """, accounts, 500, (ps, a) -> {
            ps.setString(1, a.username());
            ps.setString(2, a.passwordHash());
            ps.setString(3, a.role().name());
            ps.setString(4, a.employeeId());
            ps.setString(5, a.fullName());
            ps.setBoolean(6, a.active());
        });
    }

    @Override
    public long count() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM identity.account", Long.class);
        return total == null ? 0 : total;
    }
}
