package com.hospital.identity.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id
    private UUID id;
    private String email;
    private String passwordHash;
    private String fullName;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Enumerated(EnumType.STRING)
    private UserStatus status;
    private int failedLogins;
    private Instant lockedUntil;    // khóa tạm do nhập sai nhiều lần; khác với status LOCKED do ADMIN đặt
    private Instant createdAt;
    @Version
    private Long version;           // kiểu Long, để null: JPA biết đây là bản ghi mới dù id đã có sẵn

    public User(UUID id, String email, String passwordHash, String fullName, Role role, Instant now) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.status = UserStatus.ACTIVE;
        this.createdAt = now;
    }

    public boolean isTemporarilyLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public void loginFailed(int maxFailures, Duration lockDuration, Instant now) {
        failedLogins++;
        if (failedLogins >= maxFailures) {
            lockedUntil = now.plus(lockDuration);
            failedLogins = 0;       // hết hạn khóa thì được đủ số lần thử mới
        }
    }

    public void loginSucceeded() {
        failedLogins = 0;
        lockedUntil = null;
    }

    public void lock() {
        status = UserStatus.LOCKED;
    }

    /** ADMIN mở khóa thì gỡ luôn cả khóa tạm, để người dùng vào được ngay. */
    public void unlock() {
        status = UserStatus.ACTIVE;
        loginSucceeded();
    }
}
