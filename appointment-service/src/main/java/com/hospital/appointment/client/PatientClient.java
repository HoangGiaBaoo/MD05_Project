package com.hospital.appointment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Optional;
import java.util.UUID;

/** Rỗng = chưa có hồ sơ bệnh nhân này. */
@FeignClient(name = "patient-service", url = "${app.clients.patient-service}", dismiss404 = true)
public interface PatientClient {
    record Patient(UUID id, String fullName) {}

    @GetMapping("/internal/patients/{id}")
    Optional<Patient> find(@PathVariable UUID id);
}
