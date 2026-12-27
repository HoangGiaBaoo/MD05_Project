package com.hospital.examination.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Rỗng = không có lịch hẹn này. */
@FeignClient(name = "appointment-service", url = "${app.clients.appointment-service}", dismiss404 = true)
public interface AppointmentClient {
    record Appointment(UUID id, UUID patientId, String patientName, UUID doctorId, String doctorName, Instant startAt, String status) {}

    @GetMapping("/internal/appointments/{id}")
    Optional<Appointment> find(@PathVariable UUID id);
}
