package com.hospital.doctor;

import com.hospital.doctor.dto.Slot;
import com.hospital.doctor.entity.WorkShift;
import com.hospital.doctor.service.SlotGenerator;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SlotGeneratorTest {
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    @Test
    void chiaCaThanhCacKhungLienNhau() {
        // 8:00–9:30 giờ Việt Nam = 1:00–2:30 UTC, mỗi lượt 30 phút ⇒ 3 khung
        var slots = slots(LocalTime.of(8, 0), LocalTime.of(9, 30), 30);
        assertThat(slots).containsExactly(slot("01:00", "01:30"), slot("01:30", "02:00"), slot("02:00", "02:30"));
    }

    @Test
    void phutLeCuoiCaBiBo() {
        // 8:00–9:50 = 110 phút ⇒ 3 khung 30 phút, dư 20 phút
        assertThat(slots(LocalTime.of(8, 0), LocalTime.of(9, 50), 30)).hasSize(3).last().isEqualTo(slot("02:00", "02:30"));
        assertThat(slots(LocalTime.of(8, 0), LocalTime.of(8, 29), 30)).isEmpty();
    }

    /** Ca 6:00 sáng ở Việt Nam là 23:00 hôm trước theo UTC: lấy nhầm múi giờ của máy chủ là lệch cả ngày. */
    @Test
    void caSomThuocVeNgayHomTruocTheoUtc() {
        var shift = WorkShift.open(UUID.randomUUID(), LocalDate.of(2027, 1, 11), LocalTime.of(6, 0), LocalTime.of(7, 0), 30, VN);
        assertThat(shift.getStartAt()).isEqualTo(Instant.parse("2027-01-10T23:00:00Z"));
        assertThat(shift.getWorkDate()).isEqualTo(LocalDate.of(2027, 1, 11));
    }

    private static java.util.List<Slot> slots(LocalTime from, LocalTime to, int minutes) {
        var shift = WorkShift.open(UUID.randomUUID(), LocalDate.of(2027, 1, 11), from, to, minutes, VN);
        return SlotGenerator.slots(shift.getStartAt(), shift.getEndAt(), minutes);
    }

    private static Slot slot(String from, String to) {
        return new Slot(Instant.parse("2027-01-11T" + from + ":00Z"), Instant.parse("2027-01-11T" + to + ":00Z"));
    }
}
