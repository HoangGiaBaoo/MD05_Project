package com.hospital.appointment.service;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** BR-04: chỉ đặt giờ ở tương lai, trước tối đa một số ngày. "Ngày" tính theo lịch ở Việt Nam. */
@Component
public class BookingWindow {
    private final int maxDaysAhead;
    private final ZoneId zone;
    private final Clock clock;

    public BookingWindow(@Value("${app.booking.max-days-ahead}") int maxDaysAhead, @Value("${app.zone}") ZoneId zone, Clock clock) {
        this.maxDaysAhead = maxDaysAhead;
        this.zone = zone;
        this.clock = clock;
    }

    public void check(Instant startAt) {
        if (!startAt.isAfter(clock.instant())) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Giờ khám đã qua, vui lòng chọn giờ khác");
        check(LocalDate.ofInstant(startAt, zone));
    }

    public void check(LocalDate date) {
        var today = LocalDate.now(clock.withZone(zone));
        if (date.isBefore(today) || date.isAfter(today.plusDays(maxDaysAhead))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Chỉ đặt được lịch từ hôm nay đến " + maxDaysAhead + " ngày tới");
        }
    }
}
