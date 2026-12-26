package com.hospital.appointment.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** BR-06: bệnh nhân tự đổi hoặc hủy phải trước giờ khám một khoảng. Lễ tân không bị giới hạn này. */
@Component
public class CancellationPolicy {
    private final Duration notice;
    private final Clock clock;

    public CancellationPolicy(@Value("${app.booking.patient-change-notice}") Duration notice, Clock clock) {
        this.notice = notice;
        this.clock = clock;
    }

    public boolean patientMayChange(Instant startAt) {
        return !clock.instant().plus(notice).isAfter(startAt);
    }

    public long noticeHours() {
        return notice.toHours();
    }
}
