package com.hospital.appointment.dto;

import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentHistory;
import com.hospital.appointment.entity.AppointmentStatus;

import java.time.Instant;
import java.util.List;

public record AppointmentDetailResponse(AppointmentResponse appointment, List<Change> history) {
    public record Change(AppointmentStatus status, Instant startAt, Instant changedAt) {}

    public static AppointmentDetailResponse of(Appointment a, List<AppointmentHistory> history) {
        return new AppointmentDetailResponse(AppointmentResponse.of(a),
                history.stream().map(h -> new Change(h.getStatus(), h.getStartAt(), h.getChangedAt())).toList());
    }
}
