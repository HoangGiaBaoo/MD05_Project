package com.hospital.identity.service;

import com.hospital.identity.entity.Role;
import com.hospital.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Tài khoản giả lập để demo và chạy smoke test. Tạo bằng code chứ không bằng migration: repo công khai, mật khẩu phải đến
 * từ biến môi trường. ID cố định để doctor-service seed được hồ sơ bác sĩ trùng ID.
 */
@Component
@RequiredArgsConstructor
class DemoAccounts implements ApplicationRunner {
    private record Account(String id, String email, String fullName, Role role) {}

    private static final List<Account> ACCOUNTS = List.of(
            new Account("00000000-0000-4000-8000-000000000001", "admin@example.com", "Quản trị Demo", Role.ADMIN),
            new Account("00000000-0000-4000-8000-000000000011", "letan@example.com", "Lễ tân Demo", Role.RECEPTIONIST),
            new Account("00000000-0000-4000-8000-000000000021", "bacsi01@example.com", "Bác sĩ Demo 01", Role.DOCTOR),
            new Account("00000000-0000-4000-8000-000000000022", "bacsi02@example.com", "Bác sĩ Demo 02", Role.DOCTOR),
            new Account("00000000-0000-4000-8000-000000000031", "benhnhan01@example.com", "Bệnh nhân Demo 01", Role.PATIENT),
            new Account("00000000-0000-4000-8000-000000000032", "benhnhan02@example.com", "Bệnh nhân Demo 02", Role.PATIENT));

    private final UserRepository users;
    private final UserService service;
    @Value("${app.demo.password}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        for (Account a : ACCOUNTS) {
            UUID id = UUID.fromString(a.id());
            if (!users.existsById(id)) service.create(id, a.email(), password, a.fullName(), a.role());
        }
    }
}
