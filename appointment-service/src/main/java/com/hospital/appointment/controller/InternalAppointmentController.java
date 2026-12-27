package com.hospital.appointment.controller;

import com.hospital.appointment.dto.AppointmentSummary;
import com.hospital.appointment.service.AppointmentQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Chỉ cho service khác gọi: gateway không có route /internal, và token phải mang vai trò SERVICE. */
@RestController
@RequestMapping("/internal/appointments")
@RequiredArgsConstructor
class InternalAppointmentController {
    private final AppointmentQuery query;

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('SERVICE')")
    AppointmentSummary get(@PathVariable UUID id) {
        return query.summary(id);
    }
}
