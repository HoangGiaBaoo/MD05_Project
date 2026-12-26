package com.hospital.appointment;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RescheduleIT extends AppointmentIT {
    final UUID doctorId = UUID.randomUUID();
    final UUID patientId = UUID.randomUUID();
    final String patient = "PATIENT";

    @Test
    void doiGioThiKhungCuDatLaiDuocNgay() {
        String mine = token(patient, patientId);
        String id = book(mine, doctorId, at("01:00")).id();
        assertThat(post("/api/v1/appointments/" + id + "/confirm", token("RECEPTIONIST", UUID.randomUUID()), null).text("/data/status"))
                .isEqualTo("CONFIRMED");

        var moved = reschedule(id, mine, "01:30");
        assertThat(moved.text("/data/startAt")).isEqualTo(at("01:30").toString());
        assertThat(moved.text("/data/status")).as("đổi giờ thì phải xác nhận lại").isEqualTo("PENDING");

        assertThat(book(token(patient, UUID.randomUUID()), doctorId, at("01:00")).status()).isEqualTo(201);
        assertThat(jdbc.sql("select payload from outbox_events where event_type = 'appointment.rescheduled' and aggregate_id = ?")
                .param(id).query(String.class).single()).contains(at("01:00").toString(), at("01:30").toString());
    }

    @Test
    void khungMoiDaCoNguoiThiLichCuGiuNguyen() {
        String mine = token(patient, patientId);
        String id = book(mine, doctorId, at("01:00")).id();
        book(token(patient, UUID.randomUUID()), doctorId, at("02:00"));

        assertThat(reschedule(id, mine, "02:00").code()).isEqualTo("SLOT_ALREADY_BOOKED");

        var after = get("/api/v1/appointments/" + id, mine);
        assertThat(after.text("/data/appointment/startAt")).isEqualTo(at("01:00").toString());
        assertThat(after.body().at("/data/history")).as("lần đổi hỏng không để lại dấu vết").hasSize(1);
        assertThat(events("appointment.rescheduled", id)).isZero();
        // Khung cũ vẫn đang được giữ, người khác không lấy mất.
        assertThat(book(token(patient, UUID.randomUUID()), doctorId, at("01:00")).code()).isEqualTo("SLOT_ALREADY_BOOKED");
    }

    @Test
    void trungGioCuHoacNgoaiCaThiKhongDoi() {
        String mine = token(patient, patientId);
        String id = book(mine, doctorId, at("01:00")).id();
        assertThat(reschedule(id, mine, "01:00").code()).isEqualTo("VALIDATION_ERROR");
        assertThat(reschedule(id, mine, "01:10").code()).isEqualTo("SLOT_NOT_AVAILABLE");
        assertThat(reschedule(id, token(patient, UUID.randomUUID()), "01:30").status()).as("lịch của người khác").isEqualTo(404);
    }

    private Result reschedule(String id, String token, String time) {
        return post("/api/v1/appointments/" + id + "/reschedule", token, Map.of("startAt", at(time)));
    }
}
