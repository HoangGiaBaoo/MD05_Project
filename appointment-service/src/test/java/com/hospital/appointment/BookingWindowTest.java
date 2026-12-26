package com.hospital.appointment;

import com.hospital.appointment.service.BookingWindow;
import com.hospital.common.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingWindowTest {
    // 18:00Z ngày 10 đã là 1 giờ sáng ngày 11 ở Việt Nam ⇒ "hôm nay" là 11/01, ngày cuối đặt được là 10/02.
    static final Clock NOW = Clock.fixed(Instant.parse("2027-01-10T18:00:00Z"), ZoneOffset.UTC);
    final BookingWindow window = new BookingWindow(30, ZoneId.of("Asia/Ho_Chi_Minh"), NOW);

    @ParameterizedTest
    @CsvSource({"2027-01-10T18:00:01Z", "2027-02-10T16:59:59Z"})      // giây sau; 23:59:59 ngày 10/02 ở Việt Nam
    void trongKhoangThiDuoc(Instant startAt) {
        assertThatCode(() -> window.check(startAt)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({"2027-01-10T18:00:00Z", "2027-01-10T17:30:00Z", "2027-02-10T17:00:00Z"})
    void daQuaHoacQuaXaThiKhong(Instant startAt) {
        assertThatThrownBy(() -> window.check(startAt)).isInstanceOf(BusinessException.class);
    }

    @Test
    void homQuaTheoGioVietNamThiKhongXemDuoc() {
        assertThatThrownBy(() -> window.check(LocalDate.of(2027, 1, 10))).isInstanceOf(BusinessException.class);
        assertThatCode(() -> window.check(LocalDate.of(2027, 1, 11))).doesNotThrowAnyException();
    }
}
