package com.hospital.examination.dto;

import com.hospital.examination.entity.Examination;

import java.time.Instant;
import java.util.UUID;

/** Dòng trong danh sách: cố ý không có triệu chứng, chẩn đoán, kết luận. Muốn đọc thì mở từng kết quả. */
public record ExaminationResponse(UUID id, UUID appointmentId, String patientName, String doctorName, Instant appointmentAt, Instant createdAt) {
    public static ExaminationResponse of(Examination e) {
        return new ExaminationResponse(e.getId(), e.getAppointmentId(), e.getPatientName(), e.getDoctorName(),
                e.getAppointmentAt(), e.getCreatedAt());
    }
}
