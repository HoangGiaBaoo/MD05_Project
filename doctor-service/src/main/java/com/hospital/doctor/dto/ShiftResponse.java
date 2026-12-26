package com.hospital.doctor.dto;

import com.hospital.doctor.entity.ShiftStatus;
import com.hospital.doctor.entity.WorkShift;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ShiftResponse(UUID id, UUID doctorId, LocalDate date, Instant startAt, Instant endAt, int slotMinutes, ShiftStatus status) {
    public static ShiftResponse of(WorkShift s) {
        return new ShiftResponse(s.getId(), s.getDoctorId(), s.getWorkDate(), s.getStartAt(), s.getEndAt(), s.getSlotMinutes(), s.getStatus());
    }
}
