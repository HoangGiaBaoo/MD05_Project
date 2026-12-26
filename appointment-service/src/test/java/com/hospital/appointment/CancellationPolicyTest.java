package com.hospital.appointment;

import com.hospital.appointment.service.CancellationPolicy;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class CancellationPolicyTest {
    // Giờ khám 02:00Z, phải báo trước 2 giờ.
    @ParameterizedTest
    @CsvSource({"2027-01-10T00:00:00Z, true",
            "2027-01-11T00:00:00Z, true",      // còn đúng 2 giờ → được
            "2027-01-11T00:00:01Z, false",     // còn 1:59:59 → không
            "2027-01-11T03:00:00Z, false"})    // đã qua giờ khám
    void benhNhanChiDuocDoiTruocHaiGio(Instant now, boolean allowed) {
        var policy = new CancellationPolicy(Duration.ofHours(2), Clock.fixed(now, ZoneOffset.UTC));
        assertThat(policy.patientMayChange(Instant.parse("2027-01-11T02:00:00Z"))).isEqualTo(allowed);
    }
}
