package com.hospital.billing.repository;

import com.hospital.billing.entity.Invoice;
import com.hospital.billing.entity.InvoiceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    /** Khóa dòng: bệnh nhân và lễ tân cùng bấm thu tiền, hoặc quản trị hủy đúng lúc đó, thì phải xếp hàng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findByIdForUpdate(UUID id);

    boolean existsByExaminationId(UUID examinationId);

    Page<Invoice> findByStatusIn(Collection<InvoiceStatus> statuses, Pageable pageable);

    Page<Invoice> findByPatientIdAndStatusIn(UUID patientId, Collection<InvoiceStatus> statuses, Pageable pageable);
}
