package com.hospital.appointment;

import com.hospital.appointment.dto.BookAppointmentRequest;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Rủi ro số 1 của đề cương: đặt trùng lịch khám. */
class ConcurrentBookingIT extends AppointmentIT {
    final UUID doctorId = UUID.randomUUID();
    @Autowired MeterRegistry metrics;

    @Test
    void haiMuoiNguoiDatCungKhungGioChiMotNguoiDuoc() throws Exception {
        double booked = metrics.counter("appointments.booked").count(), conflicts = metrics.counter("appointments.slot.conflict").count();
        var results = together(20, i -> book(new CurrentUser(UUID.randomUUID(), "PATIENT"), "khoa-rieng-" + i, doctorId));

        assertThat(results.stream().filter(UUID.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(ErrorCode.SLOT_ALREADY_BOOKED::equals)).hasSize(19);
        assertThat(count("select count(*) from appointments where doctor_id = ?", doctorId)).isEqualTo(1);
        assertThat(count("select count(*) from outbox_events where payload like ?", "%" + doctorId + "%")).isEqualTo(1);
        // Hai số này lên Grafana: phải khớp với những gì đã xảy ra.
        assertThat(metrics.counter("appointments.booked").count() - booked).isEqualTo(1);
        assertThat(metrics.counter("appointments.slot.conflict").count() - conflicts).isEqualTo(19);
    }

    @Test
    void guiLapCungKhoaChiTaoMotLichVaMotEvent() throws Exception {
        var patient = new CurrentUser(UUID.randomUUID(), "PATIENT");
        var results = together(10, i -> book(patient, "cung-mot-khoa", doctorId));

        assertThat(new HashSet<>(results)).hasSize(1).allMatch(UUID.class::isInstance);
        assertThat(events("appointment.booked", results.getFirst().toString())).isEqualTo(1);
    }

    /** BR-02: hai bác sĩ khác nhau, cùng một bệnh nhân, cùng giờ. Phải ra đúng mã lỗi của mình, không phải "khung giờ đã có người đặt". */
    @Test
    void motNguoiDatHaiBacSiCungGioChiDuocMot() throws Exception {
        var patient = new CurrentUser(UUID.randomUUID(), "PATIENT");
        var results = together(6, i -> book(patient, "khoa-khac-" + i, UUID.randomUUID()));

        assertThat(results.stream().filter(UUID.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(ErrorCode.PATIENT_TIME_CONFLICT::equals)).hasSize(5);
    }

    private UUID book(CurrentUser caller, String key, UUID doctor) {
        return booking.book(caller, key, new BookAppointmentRequest(doctor, at("01:00"), null)).id();
    }

    /** Thả n luồng cùng lúc; mỗi luồng trả về id lịch hẹn hoặc ErrorCode. */
    private static List<Object> together(int n, java.util.function.IntFunction<Object> action) throws Exception {
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(n)) {
            var futures = IntStream.range(0, n).mapToObj(i -> pool.submit(() -> {
                gate.await();
                try {
                    return action.apply(i);
                } catch (BusinessException e) {
                    return (Object) e.getCode();
                }
            })).toList();
            gate.countDown();
            var out = new ArrayList<>();
            for (var f : futures) out.add(f.get(30, TimeUnit.SECONDS));
            return out;
        }
    }
}
