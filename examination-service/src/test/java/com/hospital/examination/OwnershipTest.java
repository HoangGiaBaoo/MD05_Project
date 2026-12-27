package com.hospital.examination;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import com.hospital.examination.entity.Examination;
import com.hospital.examination.service.ExaminationAccess;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnershipTest {
    final UUID patientId = UUID.randomUUID();
    final UUID doctorId = UUID.randomUUID();
    final Examination e = Examination.builder().patientId(patientId).doctorId(doctorId).items(List.of()).build();

    @Test
    void chiBenhNhanDoVaBacSiDaKham() {
        assertThat(ExaminationAccess.require(Optional.of(e), new CurrentUser(patientId, "PATIENT"))).isSameAs(e);
        assertThat(ExaminationAccess.require(Optional.of(e), new CurrentUser(doctorId, "DOCTOR"))).isSameAs(e);
    }

    /** BR-12: quản trị và lễ tân cũng nhận đúng câu trả lời như khi không có kết quả nào. */
    @Test
    void nguoiKhacNhanDungCauTraLoiNhuKhongTonTai() {
        var missing = messageOf(Optional.empty(), new CurrentUser(patientId, "PATIENT"));
        for (var caller : new CurrentUser[]{new CurrentUser(UUID.randomUUID(), "PATIENT"), new CurrentUser(UUID.randomUUID(), "DOCTOR"),
                new CurrentUser(patientId, "DOCTOR"), new CurrentUser(doctorId, "PATIENT"),
                new CurrentUser(patientId, "ADMIN"), new CurrentUser(patientId, "RECEPTIONIST")}) {
            assertThat(messageOf(Optional.of(e), caller)).isEqualTo(missing);
        }
    }

    private static String messageOf(Optional<Examination> found, CurrentUser caller) {
        var holder = new String[1];
        assertThatThrownBy(() -> ExaminationAccess.require(found, caller)).isInstanceOfSatisfying(BusinessException.class, error -> {
            assertThat(error.getCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
            holder[0] = error.getMessage();
        });
        return holder[0];
    }
}
