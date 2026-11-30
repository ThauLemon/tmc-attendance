package com.tmc.attendance.identity.account;

import com.tmc.attendance.audit.rbac.Role;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Tạo dữ liệu demo: nhân viên E0001..E1400 (~800 Bình Dương + ~600 Long An) và tài khoản quản trị.
 * Chỉ bật khi identity.seed-demo-data=true. Để khởi động nhanh, mọi nhân viên demo dùng chung một bản băm PIN;
 * môi trường thật không dùng lớp này.
 */
@Component
@ConditionalOnProperty(name = "identity.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final IAccountRepository accounts;
    private final int employeeCount;
    private final String employeePin;
    private final String staffPassword;

    public DemoDataSeeder(IAccountRepository accounts,
                          @Value("${identity.demo-employee-count:1400}") int employeeCount,
                          @Value("${identity.demo-employee-pin:123456}") String employeePin,
                          @Value("${identity.demo-staff-password:Tmc@2026}") String staffPassword) {
        this.accounts = accounts;
        this.employeeCount = employeeCount;
        this.employeePin = employeePin;
        this.staffPassword = staffPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        PasswordHasher hasher = new PasswordHasher();
        String pinHash = hasher.hash(employeePin);
        List<Account> seed = new ArrayList<>(employeeCount + 5);
        for (int i = 1; i <= employeeCount; i++) {
            String id = "E%04d".formatted(i);
            seed.add(new Account(id, pinHash, Role.EMPLOYEE, id, "Nhân viên " + id, true));
        }
        String staffHash = hasher.hash(staffPassword);
        seed.add(new Account("admin", staffHash, Role.ADMIN, null, "Quản trị hệ thống", true));
        seed.add(new Account("hr01", staffHash, Role.HR, null, "Nhân sự", true));
        seed.add(new Account("guard01", staffHash, Role.SECURITY, null, "Bảo vệ cổng", true));
        seed.add(new Account("sup01", staffHash, Role.SUPERVISOR, null, "Quản đốc", true));
        seed.add(new Account("exec01", staffHash, Role.EXECUTIVE, null, "Ban điều hành", true));
        accounts.insertIfAbsent(seed);
        log.info("Dữ liệu demo sẵn sàng: {} tài khoản", accounts.count());
    }
}
