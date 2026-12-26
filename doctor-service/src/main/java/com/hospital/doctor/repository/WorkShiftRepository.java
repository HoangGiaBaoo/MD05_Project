package com.hospital.doctor.repository;

import com.hospital.doctor.entity.ShiftStatus;
import com.hospital.doctor.entity.WorkShift;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkShiftRepository extends JpaRepository<WorkShift, UUID> {
    List<WorkShift> findByDoctorIdAndWorkDateBetweenOrderByStartAt(UUID doctorId, LocalDate from, LocalDate to);

    List<WorkShift> findByDoctorIdAndWorkDateAndStatusOrderByStartAt(UUID doctorId, LocalDate date, ShiftStatus status);

    boolean existsByDoctorIdAndWorkDate(UUID doctorId, LocalDate date);

    /** Khóa dòng: hai người cùng bấm hủy thì chỉ một người hủy được, và chỉ một event được phát. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from WorkShift s where s.id = :id")
    Optional<WorkShift> findByIdForUpdate(UUID id);
}
