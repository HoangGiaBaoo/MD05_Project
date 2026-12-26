package com.hospital.doctor.dto;

import com.hospital.doctor.entity.Doctor;

import java.util.UUID;

public record DoctorResponse(UUID id, String fullName, SpecialtyResponse specialty, String description) {
    public static DoctorResponse of(Doctor d) {
        return new DoctorResponse(d.getId(), d.getFullName(), SpecialtyResponse.of(d.getSpecialty()), d.getDescription());
    }
}
