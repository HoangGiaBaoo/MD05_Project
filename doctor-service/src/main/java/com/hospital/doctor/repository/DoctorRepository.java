package com.hospital.doctor.repository;

import com.hospital.doctor.entity.Doctor;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface DoctorRepository extends JpaRepository<Doctor, UUID> {
    /** pattern đã ở dạng chữ thường, có dấu % và đã thoát ký tự đặc biệt. */
    @EntityGraph(attributePaths = "specialty")   // lấy luôn chuyên khoa, không thì mỗi bác sĩ một câu truy vấn nữa
    @Query("""
            select d from Doctor d
            where (:specialtyId is null or d.specialty.id = :specialtyId) and lower(d.fullName) like :pattern escape '\\'""")
    Page<Doctor> search(UUID specialtyId, String pattern, Pageable pageable);

    @EntityGraph(attributePaths = "specialty")
    Optional<Doctor> findWithSpecialtyById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Doctor d where d.id = :id")
    Optional<Doctor> findByIdForUpdate(UUID id);
}
