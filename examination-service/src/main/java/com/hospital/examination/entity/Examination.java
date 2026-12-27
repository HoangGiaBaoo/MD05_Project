package com.hospital.examination.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Kết quả của một lần khám. Chỉ ghi một lần, không có method nào để sửa. */
@Entity
@Table(name = "examinations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Examination {
    @Id
    private UUID id;
    private UUID appointmentId;
    private UUID patientId;
    private UUID doctorId;
    private String patientName;
    private String doctorName;
    private Instant appointmentAt;
    private String symptoms;
    private String diagnosis;
    private String conclusion;
    private Instant createdAt;
    @ElementCollection
    @CollectionTable(name = "examination_items", joinColumns = @JoinColumn(name = "examination_id"))
    private List<ExaminationItem> items;

    @Builder
    private Examination(UUID appointmentId, UUID patientId, String patientName, UUID doctorId, String doctorName, Instant appointmentAt,
                        String symptoms, String diagnosis, String conclusion, List<ExaminationItem> items, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.appointmentId = appointmentId;
        this.patientId = patientId;
        this.patientName = patientName;
        this.doctorId = doctorId;
        this.doctorName = doctorName;
        this.appointmentAt = appointmentAt;
        this.symptoms = symptoms;
        this.diagnosis = diagnosis;
        this.conclusion = conclusion;
        this.items = items;
        this.createdAt = createdAt;
    }
}
