package com.hospital.patient.repository;

import com.hospital.patient.entity.Patient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID> {
    /** pattern đã ở dạng chữ thường, có dấu % và đã thoát ký tự đặc biệt. */
    @Query("select p from Patient p where lower(p.fullName) like :pattern escape '\\' or p.phone like :pattern escape '\\'")
    Page<Patient> search(String pattern, Pageable pageable);
}
