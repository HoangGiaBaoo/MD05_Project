package com.hospital.examination.repository;

import com.hospital.examination.entity.Examination;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExaminationRepository extends JpaRepository<Examination, UUID> {
    Page<Examination> findByPatientId(UUID patientId, Pageable pageable);

    Page<Examination> findByDoctorId(UUID doctorId, Pageable pageable);
}
