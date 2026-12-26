package com.hospital.patient.dto;

import com.hospital.patient.entity.Gender;
import com.hospital.patient.entity.Patient;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PatientResponse(UUID id, String fullName, LocalDate dateOfBirth, Gender gender, String phone, String address,
                              Instant createdAt) {
    public static PatientResponse of(Patient p) {
        return new PatientResponse(p.getId(), p.getFullName(), p.getDateOfBirth(), p.getGender(), p.getPhone(), p.getAddress(), p.getCreatedAt());
    }
}
