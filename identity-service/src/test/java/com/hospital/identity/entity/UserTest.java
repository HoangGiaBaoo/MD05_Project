package com.hospital.identity.entity;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {
    final Instant now = Instant.parse("2027-01-11T02:00:00Z");
    final Duration lock = Duration.ofMinutes(15);
    final User user = new User(UUID.randomUUID(), "a@example.com", "hash", "Demo", Role.PATIENT, now);

    @Test
    void saiNamLanLienTiepThiKhoaMuoiLamPhut() {
        fail(4);
        assertThat(user.isTemporarilyLocked(now)).isFalse();
        fail(1);
        assertThat(user.isTemporarilyLocked(now.plus(Duration.ofMinutes(14)).plusSeconds(59))).isTrue();
        assertThat(user.isTemporarilyLocked(now.plus(lock))).isFalse();   // đúng 15 phút thì mở
    }

    @Test
    void dangNhapDungThiDemLaiTuDau() {
        fail(4);
        user.loginSucceeded();
        fail(4);
        assertThat(user.isTemporarilyLocked(now)).isFalse();
    }

    @Test
    void adminMoKhoaThiGoCaKhoaTam() {
        fail(5);
        user.lock();
        user.unlock();
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.isTemporarilyLocked(now)).isFalse();
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) user.loginFailed(5, lock, now);
    }
}
