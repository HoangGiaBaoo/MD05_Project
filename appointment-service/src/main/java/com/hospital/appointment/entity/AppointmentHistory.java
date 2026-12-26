package com.hospital.appointment.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Mỗi lần lịch hẹn đổi là thêm một dòng: ai đổi, lúc nào, thành ra sao. */
@Entity
@Table(name = "appointment_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppointmentHistory {
    @Id
    private UUID id;
    private UUID appointmentId;
    @Enumerated(EnumType.STRING)
    private AppointmentStatus status;
    private Instant startAt;
    private UUID changedBy;      // null = hệ thống
    private Instant changedAt;

    public AppointmentHistory(Appointment a, UUID changedBy, Instant now) {
        this.id = UUID.randomUUID();
        this.appointmentId = a.getId();
        this.status = a.getStatus();
        this.startAt = a.getStartAt();
        this.changedBy = changedBy;
        this.changedAt = now;
    }
}
