package com.hospital.patient.controller;

import com.hospital.patient.dto.PatientSummary;
import com.hospital.patient.service.PatientService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Chỉ cho service khác gọi: gateway không có route /internal, và token phải mang vai trò SERVICE. */
@RestController
@RequestMapping("/internal/patients")
@RequiredArgsConstructor
class InternalPatientController {
    private final PatientService patients;

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('SERVICE')")
    PatientSummary summary(@PathVariable UUID id) {
        return patients.summary(id);
    }
}
