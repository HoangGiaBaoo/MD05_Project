package com.hospital.appointment.dto;

import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentStatus;

import java.time.Instant;
import java.util.UUID;

/** Trả cho examination-service. Họ tên đi đường này vì event không được chứa họ tên. */
public record AppointmentSummary(UUID id, UUID patientId, String patientName, UUID doctorId, String doctorName,
                                 Instant startAt, AppointmentStatus status) {
    public static AppointmentSummary of(Appointment a) {
        return new AppointmentSummary(a.getId(), a.getPatientId(), a.getPatientName(), a.getDoctorId(), a.getDoctorName(),
                a.getStartAt(), a.getStatus());
    }
}
