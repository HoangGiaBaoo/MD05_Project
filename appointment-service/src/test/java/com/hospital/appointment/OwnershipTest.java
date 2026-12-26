package com.hospital.appointment;

import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.service.AppointmentAccess;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnershipTest {
    final UUID patientId = UUID.randomUUID();
    final UUID doctorId = UUID.randomUUID();
    final Instant start = Instant.parse("2027-01-11T02:00:00Z");
    final Appointment a = Appointment.book(patientId, "Bệnh nhân", doctorId, "Bác sĩ", start, start.plusSeconds(1800), start);

    @Test
    void chuLichVaLeTanXemDuoc() {
        for (var caller : new CurrentUser[]{new CurrentUser(patientId, "PATIENT"), new CurrentUser(doctorId, "DOCTOR"),
                new CurrentUser(UUID.randomUUID(), "RECEPTIONIST")}) {
            assertThat(AppointmentAccess.require(Optional.of(a), caller)).isSameAs(a);
        }
    }

    /** Trùng id nhưng sai vai trò cũng không được: bác sĩ không xem được lịch với tư cách bệnh nhân. */
    @Test
    void nguoiKhacNhanDungCauTraLoiNhuKhongTonTai() {
        var missing = messageOf(Optional.empty(), new CurrentUser(patientId, "PATIENT"));
        for (var caller : new CurrentUser[]{new CurrentUser(UUID.randomUUID(), "PATIENT"), new CurrentUser(UUID.randomUUID(), "DOCTOR"),
                new CurrentUser(patientId, "DOCTOR"), new CurrentUser(doctorId, "PATIENT"), new CurrentUser(patientId, "ADMIN")}) {
            assertThat(messageOf(Optional.of(a), caller)).isEqualTo(missing);
        }
    }

    private static String messageOf(Optional<Appointment> found, CurrentUser caller) {
        var holder = new String[1];
        assertThatThrownBy(() -> AppointmentAccess.require(found, caller)).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
            holder[0] = e.getMessage();
        });
        return holder[0];
    }
}
