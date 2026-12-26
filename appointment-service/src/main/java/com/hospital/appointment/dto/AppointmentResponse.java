package com.hospital.appointment.dto;

import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentStatus;

import java.time.Instant;
import java.util.UUID;

public record AppointmentResponse(UUID id, UUID patientId, String patientName, UUID doctorId, String doctorName,
                                  Instant startAt, Instant endAt, AppointmentStatus status, String cancelReason) {
    public static AppointmentResponse of(Appointment a) {
        return new AppointmentResponse(a.getId(), a.getPatientId(), a.getPatientName(), a.getDoctorId(), a.getDoctorName(),
                a.getStartAt(), a.getEndAt(), a.getStatus(), a.getCancelReason());
    }
}
