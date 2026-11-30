package com.tmc.attendance.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Kiểm thử JdbcAuditWriter và JdbcAuditReader trên H2 chế độ PostgreSQL với đúng audit-schema.sql. */
class JdbcAuditWriterAndReaderTest {

    private JdbcAuditWriter writer;
    private JdbcAuditReader reader;

    @BeforeEach
    void setUp() {
        String dbName = "audit_test_" + UUID.randomUUID().toString().replace("-", "");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + dbName + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("audit-schema.sql")).execute(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        this.writer = new JdbcAuditWriter(jdbc);
        this.reader = new JdbcAuditReader(jdbc);
    }

    @Test
    void writesAndQueriesAuditRecordsInDescendingOrder() {
        Instant t1 = Instant.parse("2026-11-30T08:00:00Z");
        Instant t2 = Instant.parse("2026-11-30T08:05:00Z");

        writer.write(new AuditRecord(t1, "hr-01", "DEVICE_REVOKE", "dev-01", "lost phone"));
        writer.write(new AuditRecord(t2, "emp-02", "RBAC_DENIED", "GET /api/audit", "role=EMPLOYEE"));

        List<AuditRecord> recent = reader.findRecent(10);
        assertEquals(2, recent.size());
        assertEquals("RBAC_DENIED", recent.get(0).action());
        assertEquals("emp-02", recent.get(0).actor());
        assertEquals("DEVICE_REVOKE", recent.get(1).action());

        List<AuditRecord> byActor = reader.findByActor("hr-01", 10);
        assertEquals(1, byActor.size());
        assertEquals("dev-01", byActor.get(0).target());

        List<AuditRecord> byAction = reader.findByAction("RBAC_DENIED", 10);
        assertEquals(1, byAction.size());
        assertEquals("emp-02", byAction.get(0).actor());
    }

    @Test
    void rejectsInvalidAuditInputAndInvalidLimit() {
        Instant now = Instant.parse("2026-11-30T08:00:00Z");

        assertThrows(NullPointerException.class, () -> writer.write(null));
        assertThrows(NullPointerException.class,
                () -> writer.write(new AuditRecord(null, "hr-01", "TEST", "t", "d")));
        assertThrows(IllegalArgumentException.class,
                () -> writer.write(new AuditRecord(now, "  ", "TEST", "t", "d")));
        assertThrows(IllegalArgumentException.class,
                () -> writer.write(new AuditRecord(now, "hr-01", "", "t", "d")));

        assertThrows(IllegalArgumentException.class, () -> reader.findRecent(0));
        assertThrows(IllegalArgumentException.class, () -> reader.findByActor(" ", 5));
        assertThrows(IllegalArgumentException.class, () -> reader.findByAction("", 5));
    }

    @Test
    void enforcesAppendOnlyInterfaceContractWithoutUpdateOrDelete() {
        Method[] interfaceMethods = IAuditWriter.class.getDeclaredMethods();
        assertEquals(1, interfaceMethods.length);
        assertEquals("write", interfaceMethods[0].getName());

        boolean hasMutatingMethod = Arrays.stream(JdbcAuditWriter.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(name -> name.toLowerCase().contains("update") || name.toLowerCase().contains("delete"));
        assertFalse(hasMutatingMethod, "JdbcAuditWriter không được có hàm update hoặc delete (ISP)");
    }
}
