package com.hospital.appointment;

import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentStatus;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static com.hospital.appointment.entity.AppointmentStatus.CANCELLED;
import static com.hospital.appointment.entity.AppointmentStatus.COMPLETED;
import static com.hospital.appointment.entity.AppointmentStatus.CONFIRMED;
import static com.hospital.appointment.entity.AppointmentStatus.NO_SHOW;
import static com.hospital.appointment.entity.AppointmentStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppointmentStatusTest {
    static final Instant START = Instant.parse("2027-01-11T02:00:00Z");
    static final Instant BEFORE = START.minusSeconds(3600);
    static final Instant AFTER = START.plusSeconds(60);

    /** Đúng bằng bảng chuyển trong docs/01-nghiep-vu.md §4; mọi cặp không liệt kê đều phải bị từ chối. */
    @Test
    void chiChoPhepDungCacCapTrongBang() {
        var allowed = Set.of("PENDING>CONFIRMED", "PENDING>CANCELLED",
                "CONFIRMED>PENDING", "CONFIRMED>COMPLETED", "CONFIRMED>CANCELLED", "CONFIRMED>NO_SHOW");
        for (var from : AppointmentStatus.values()) {
            for (var to : AppointmentStatus.values()) {
                assertThat(from.canMoveTo(to)).as(from + ">" + to).isEqualTo(allowed.contains(from + ">" + to));
            }
        }
        assertThat(AppointmentStatus.HOLDING_SLOT).containsExactlyInAnyOrder(PENDING, CONFIRMED, COMPLETED);
    }

    @Test
    void doiGioThiPhaiXacNhanLai() {
        var a = booked();
        a.reschedule(START.plusSeconds(1800), START.plusSeconds(3600), BEFORE);
        assertThat(a.getStatus()).as("đang chờ thì vẫn chờ").isEqualTo(PENDING);

        a.confirm(BEFORE);
        a.reschedule(START, START.plusSeconds(1800), BEFORE);
        assertThat(a.getStatus()).isEqualTo(PENDING);
        assertThat(a.getStartAt()).isEqualTo(START);
    }

    @Test
    void daHuyThiKhongLamGiDuocNua() {
        var a = booked();
        a.cancel("bận việc");
        assertThat(a.getStatus()).isEqualTo(CANCELLED);
        assertInvalid(() -> a.confirm(BEFORE));
        assertInvalid(() -> a.reschedule(START.plusSeconds(1800), START.plusSeconds(3600), BEFORE));
        assertInvalid(() -> a.cancel("lần nữa"));
        assertThat(a.getStartAt()).as("đổi giờ hỏng thì giờ cũ còn nguyên").isEqualTo(START);
    }

    @Test
    void xacNhanTruocGioKhamConKhongDenThiSauGioKham() {
        var a = booked();
        assertInvalid(() -> a.confirm(START));
        a.confirm(BEFORE);
        assertThat(a.getStatus()).isEqualTo(CONFIRMED);
        assertInvalid(() -> a.markNoShow(BEFORE));
        a.markNoShow(AFTER);
        assertThat(a.getStatus()).isEqualTo(NO_SHOW);
    }

    @Test
    void chiLichDaXacNhanMoiThanhDaKham() {
        var a = booked();
        assertInvalid(a::complete);
        a.confirm(BEFORE);
        a.complete();
        assertThat(a.getStatus()).isEqualTo(COMPLETED);
        assertInvalid(a::complete);
        assertInvalid(() -> a.cancel("đổi ý"));
    }

    /** Từ lúc bác sĩ bắt đầu ghi kết quả tới lúc event báo khám xong tới nơi, lịch vẫn là CONFIRMED nhưng không đổi được nữa. */
    @Test
    void dangGhiKetQuaThiChiConDiToiDaKham() {
        var a = booked();
        a.startExamination(BEFORE);
        assertThat(a.isExaminationStarted()).as("chưa xác nhận thì không giữ").isFalse();
        a.confirm(BEFORE);
        a.startExamination(BEFORE);
        assertInvalid(() -> a.cancel("đổi ý"));
        assertInvalid(() -> a.reschedule(START.plusSeconds(1800), START.plusSeconds(3600), BEFORE));
        assertInvalid(() -> a.markNoShow(AFTER));
        assertThat(a.getStartAt()).isEqualTo(START);
        a.complete();
        assertThat(a.getStatus()).isEqualTo(COMPLETED);
    }

    private static Appointment booked() {
        return Appointment.book(UUID.randomUUID(), "Bệnh nhân", UUID.randomUUID(), "Bác sĩ", START, START.plusSeconds(1800), BEFORE);
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_STATE));
    }
}
