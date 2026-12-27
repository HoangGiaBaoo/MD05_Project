package com.hospital.appointment.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BookingMetricsTest {
    /** Chưa ai đặt lịch thì /actuator/prometheus vẫn phải có số 0, nếu không Grafana bỏ sót lượt đặt đầu tiên. */
    @Test
    void boDemCoMatTuLucKhoiDong() {
        var registry = new SimpleMeterRegistry();
        new BookingMetrics(registry);
        assertThat(registry.get("appointments.booked").counter().count()).isZero();
        assertThat(registry.get("appointments.slot.conflict").counter().count()).isZero();
    }
}
