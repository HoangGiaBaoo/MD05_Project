package com.hospital.appointment.controller;

import com.hospital.appointment.dto.AppointmentSummary;
import com.hospital.appointment.service.AppointmentQuery;
import com.hospital.appointment.service.AppointmentWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Chỉ cho service khác gọi: gateway không có route /internal, và token phải mang vai trò SERVICE. */
@RestController
@RequestMapping("/internal/appointments")
@RequiredArgsConstructor
class InternalAppointmentController {
    private final AppointmentQuery query;
    private final AppointmentWriter writer;

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('SERVICE')")
    AppointmentSummary get(@PathVariable UUID id) {
        return query.summary(id);
    }

    @PostMapping("/{id}/start-examination")
    @PreAuthorize("hasRole('SERVICE')")
    AppointmentSummary startExamination(@PathVariable UUID id, @RequestParam UUID doctorId) {
        return writer.startExamination(id, doctorId);
    }
}
