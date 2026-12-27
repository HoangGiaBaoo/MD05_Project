package com.hospital.examination.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Rỗng = không có lịch hẹn này, hoặc không phải của bác sĩ này. */
@FeignClient(name = "appointment-service", url = "${app.clients.appointment-service}", dismiss404 = true)
public interface AppointmentClient {
    record Appointment(UUID id, UUID patientId, String patientName, UUID doctorId, String doctorName, Instant startAt, String status) {}

    /** Vừa hỏi vừa giữ: lịch CONFIRMED thì từ lúc này không ai hủy hay đổi giờ được nữa. Gọi lại nhiều lần cũng như một lần. */
    @PostMapping("/internal/appointments/{id}/start-examination")
    Optional<Appointment> startExamination(@PathVariable UUID id, @RequestParam UUID doctorId);
}
