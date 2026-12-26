package com.hospital.doctor.dto;

import com.hospital.doctor.entity.Specialty;

import java.util.UUID;

public record SpecialtyResponse(UUID id, String code, String name) {
    public static SpecialtyResponse of(Specialty s) {
        return new SpecialtyResponse(s.getId(), s.getCode(), s.getName());
    }
}
