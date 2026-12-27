package com.hospital.examination.service;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.messaging.OutboxService;
import com.hospital.examination.client.AppointmentClient.Appointment;
import com.hospital.examination.dto.CreateExaminationRequest;
import com.hospital.examination.dto.ExaminationDetailResponse;
import com.hospital.examination.entity.Examination;
import com.hospital.examination.entity.ExaminationItem;
import com.hospital.examination.repository.ExaminationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Kết quả khám và event nằm chung một transaction: cùng được lưu hoặc cùng mất. */
@Slf4j
@Component
@RequiredArgsConstructor
class ExaminationWriter {
    static final String ALREADY_EXAMINED = "Lịch hẹn này đã có kết quả khám";

    /** BR-13: chỉ có ID, mã dịch vụ và số lượng. Kafka giữ message nhiều ngày, ai đọc được topic cũng không biết bệnh nhân bị gì. */
    record ExaminationCompleted(UUID examinationId, UUID appointmentId, UUID patientId, UUID doctorId, List<ExaminationItem> items) {}

    private final ExaminationRepository examinations;
    private final OutboxService outbox;
    private final Clock clock;

    @Transactional
    public ExaminationDetailResponse save(Appointment appointment, CreateExaminationRequest request) {
        var examination = Examination.builder()
                .appointmentId(appointment.id()).appointmentAt(appointment.startAt())
                .patientId(appointment.patientId()).patientName(appointment.patientName())
                .doctorId(appointment.doctorId()).doctorName(appointment.doctorName())
                .symptoms(request.symptoms().strip()).diagnosis(request.diagnosis().strip()).conclusion(request.conclusion().strip())
                .items(request.items().stream().map(i -> new ExaminationItem(i.code(), i.quantity())).toList())
                .createdAt(clock.instant()).build();
        try {
            examination = examinations.saveAndFlush(examination);
        } catch (DataIntegrityViolationException e) {
            // Đọc theo tên ràng buộc, lỗi khác thì để nguyên cho lộ ra: đừng báo nhầm một lỗi lập trình thành "đã có kết quả".
            if (e.getCause() instanceof ConstraintViolationException c && "ux_examinations_appointment".equals(c.getConstraintName())) {
                throw new BusinessException(ErrorCode.INVALID_STATE, ALREADY_EXAMINED);
            }
            throw e;
        }
        outbox.append("examination.completed", examination.getId(), new ExaminationCompleted(examination.getId(),
                appointment.id(), appointment.patientId(), appointment.doctorId(), List.copyOf(examination.getItems())));
        log.info("Examination recorded examinationId={} appointmentId={}", examination.getId(), appointment.id());
        return ExaminationDetailResponse.of(examination);
    }
}
