package com.hospital.appointment.repository;

import com.hospital.appointment.entity.AppointmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AppointmentHistoryRepository extends JpaRepository<AppointmentHistory, UUID> {
    List<AppointmentHistory> findByAppointmentIdOrderByChangedAt(UUID appointmentId);
}
