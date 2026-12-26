package com.hospital.appointment.repository;

import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID>, JpaSpecificationExecutor<Appointment> {
    /** Khóa dòng: đổi giờ và hủy cùng một lịch phải xếp hàng, người sau thấy kết quả của người trước. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :id")
    Optional<Appointment> findByIdForUpdate(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from Appointment a where a.doctorId = :doctorId and a.startAt >= :from and a.startAt < :to
            and a.slotTakenAt < :takenBefore and a.status in :statuses""")
    List<Appointment> findInRangeForUpdate(UUID doctorId, Instant from, Instant to, Instant takenBefore, Collection<AppointmentStatus> statuses);

    @Query("select a.startAt from Appointment a where a.doctorId = :doctorId and a.startAt in :candidates and a.status in :statuses")
    Set<Instant> findTaken(UUID doctorId, Collection<Instant> candidates, Collection<AppointmentStatus> statuses);
}
