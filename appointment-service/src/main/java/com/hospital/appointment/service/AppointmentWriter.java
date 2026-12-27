package com.hospital.appointment.service;

import com.hospital.appointment.client.DoctorClient;
import com.hospital.appointment.client.PatientClient;
import com.hospital.appointment.dto.AppointmentResponse;
import com.hospital.appointment.dto.AppointmentSummary;
import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentHistory;
import com.hospital.appointment.entity.AppointmentStatus;
import com.hospital.appointment.repository.AppointmentHistoryRepository;
import com.hospital.appointment.repository.AppointmentRepository;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.idempotency.IdempotencyService;
import com.hospital.common.messaging.OutboxService;
import com.hospital.common.security.CurrentUser;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Mọi thay đổi trên lịch hẹn. Mỗi method là một transaction gồm lịch hẹn, lịch sử và event: cùng được lưu hoặc cùng mất.
 * Không method nào ở đây gọi service khác.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentWriter {
    private static final String BOOK = "appointment.book";

    record AppointmentChanged(UUID appointmentId, UUID patientId, UUID doctorId, Instant startAt) {}

    record AppointmentRescheduled(UUID appointmentId, UUID patientId, UUID doctorId, Instant startAt, Instant oldStartAt) {}

    private final AppointmentRepository appointments;
    private final AppointmentHistoryRepository history;
    private final OutboxService outbox;
    private final IdempotencyService idempotency;
    private final CancellationPolicy cancellation;
    private final MeterRegistry metrics;
    private final Clock clock;

    /** Yêu cầu này đã được xử lý trước đó chưa (BR-05). */
    @Transactional(readOnly = true)
    public Optional<AppointmentResponse> alreadyBooked(UUID callerId, String key, UUID patientId, UUID doctorId, Instant startAt) {
        return idempotency.find(callerId, BOOK, key, hash(patientId, doctorId, startAt))
                .map(id -> AppointmentResponse.of(appointments.findById(id).orElseThrow()));
    }

    @Transactional
    public AppointmentResponse book(UUID callerId, String key, PatientClient.Patient patient, UUID doctorId, DoctorClient.SlotCheck slot) {
        var done = idempotency.claim(callerId, BOOK, key, hash(patient.id(), doctorId, slot.startAt()));
        if (done.isPresent()) return AppointmentResponse.of(appointments.findById(done.get()).orElseThrow());

        var a = Appointment.book(patient.id(), patient.fullName(), doctorId, slot.doctorName(), slot.startAt(), slot.endAt(), clock.instant());
        flushOrTranslate(a);
        publish("appointment.booked", a, callerId);
        idempotency.complete(callerId, BOOK, key, a.getId());
        metrics.counter("appointments.booked").increment();
        return AppointmentResponse.of(a);
    }

    /** checkedStartAt là giờ vừa hỏi doctor-service. Trong lúc hỏi mà lịch bị đổi sang giờ khác thì câu trả lời đó không còn đúng. */
    @Transactional
    public AppointmentResponse confirm(CurrentUser caller, UUID id, Instant checkedStartAt) {
        var a = lock(caller, id);
        if (!a.getStartAt().equals(checkedStartAt)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "Lịch hẹn vừa được đổi giờ, vui lòng tải lại");
        }
        a.confirm(clock.instant());
        publish("appointment.confirmed", a, caller.id());
        return AppointmentResponse.of(a);
    }

    /** Một câu update nhả khung cũ và giữ khung mới cùng lúc; khung mới đã có người thì rollback, lịch cũ còn nguyên. */
    @Transactional
    public AppointmentResponse reschedule(CurrentUser caller, UUID id, DoctorClient.SlotCheck slot) {
        var a = lock(caller, id);
        Instant oldStartAt = a.getStartAt();
        if (oldStartAt.equals(slot.startAt())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Giờ khám mới trùng với giờ hiện tại");
        }
        a.reschedule(slot.startAt(), slot.endAt(), clock.instant());
        requireEnoughNotice(caller, oldStartAt);
        flushOrTranslate(a);
        outbox.append("appointment.rescheduled", id,
                new AppointmentRescheduled(id, a.getPatientId(), a.getDoctorId(), a.getStartAt(), oldStartAt));
        remember(a, caller.id());
        return AppointmentResponse.of(a);
    }

    @Transactional
    public AppointmentResponse cancel(CurrentUser caller, UUID id, String reason) {
        var a = lock(caller, id);
        a.cancel(reason);
        requireEnoughNotice(caller, a.getStartAt());
        publish("appointment.cancelled", a, caller.id());
        return AppointmentResponse.of(a);
    }

    @Transactional
    public AppointmentResponse markNoShow(CurrentUser caller, UUID id) {
        var a = lock(caller, id);
        a.markNoShow(clock.instant());
        remember(a, caller.id());
        return AppointmentResponse.of(a);
    }

    /**
     * Ca làm việc bị hủy: hủy mọi lịch chưa khám trong ca, mỗi lịch một event để từng bệnh nhân được báo.
     * Chỉ tính lịch giữ chỗ từ trước lúc hủy ca: event có thể tới muộn, khi ca đã được mở lại và có người đặt.
     */
    @Transactional
    public void cancelForShift(UUID doctorId, Instant from, Instant to, Instant cancelledAt) {
        var affected = appointments.findInRangeForUpdate(doctorId, from, to, cancelledAt,
                List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED));
        affected.removeIf(Appointment::isExaminationStarted);     // khám sớm, trước giờ của ca: đã có kết quả thì không hủy nữa
        for (var a : affected) {
            a.cancel("Bác sĩ hủy ca làm việc");
            publish("appointment.cancelled", a, null);
        }
        log.info("Appointments cancelled with shift doctorId={} count={}", doctorId, affected.size());
    }

    /** examination-service gọi ngay trước khi lưu kết quả. Lịch không ở trạng thái khám được thì trả nguyên trạng để bên đó báo lỗi. */
    @Transactional
    public AppointmentSummary startExamination(UUID id, UUID doctorId) {
        var a = lock(new CurrentUser(doctorId, "DOCTOR"), id);
        a.startExamination(clock.instant());
        return AppointmentSummary.of(a);
    }

    /** Event examination.completed đã tới. Không phát event tiếp: notification-service nghe thẳng event đó. */
    @Transactional
    public void complete(UUID id) {
        var a = appointments.findByIdForUpdate(id).orElseThrow(() -> new IllegalStateException("Unknown appointment " + id));
        a.complete();
        remember(a, null);
    }

    private Appointment lock(CurrentUser caller, UUID id) {
        return AppointmentAccess.require(appointments.findByIdForUpdate(id), caller);
    }

    /** Gọi SAU khi đổi trạng thái: lịch đã khám xong thì phải báo "đã xong", không phải "quá trễ". Ném lỗi là rollback cả thay đổi. */
    private void requireEnoughNotice(CurrentUser caller, Instant startAt) {
        if (caller.is("PATIENT") && !cancellation.patientMayChange(startAt)) {
            throw new BusinessException(ErrorCode.TOO_LATE_TO_CHANGE,
                    "Chỉ tự đổi hoặc hủy được trước giờ khám ít nhất " + cancellation.noticeHours() + " giờ, vui lòng liên hệ quầy lễ tân");
        }
    }

    private void publish(String eventType, Appointment a, UUID changedBy) {
        outbox.append(eventType, a.getId(), new AppointmentChanged(a.getId(), a.getPatientId(), a.getDoctorId(), a.getStartAt()));
        remember(a, changedBy);
    }

    private void remember(Appointment a, UUID changedBy) {
        history.save(new AppointmentHistory(a, changedBy, clock.instant()));
        log.info("Appointment changed appointmentId={} status={}", a.getId(), a.getStatus());
    }

    /** Flush ngay để vi phạm index lộ ra ở đây, không phải lúc commit khi đã hết cơ hội đổi thành câu báo lỗi dễ hiểu. */
    private void flushOrTranslate(Appointment a) {
        try {
            appointments.saveAndFlush(a);
        } catch (DataIntegrityViolationException e) {
            throw translate(e);
        }
    }

    private RuntimeException translate(DataIntegrityViolationException e) {
        String name = e.getCause() instanceof ConstraintViolationException c ? String.valueOf(c.getConstraintName()) : "";
        return switch (name) {
            case "ux_appointments_doctor_slot" -> {
                metrics.counter("appointments.slot.conflict").increment();   // số lần database chặn được đặt trùng (BR-01)
                yield new BusinessException(ErrorCode.SLOT_ALREADY_BOOKED, "Khung giờ này vừa có người đặt, vui lòng chọn khung giờ khác");
            }
            case "ux_appointments_patient_time" -> new BusinessException(ErrorCode.PATIENT_TIME_CONFLICT,
                    "Bệnh nhân đã có lịch khám khác vào giờ này");
            default -> e;
        };
    }

    private static String hash(UUID patientId, UUID doctorId, Instant startAt) {
        return patientId + "|" + doctorId + "|" + startAt;
    }
}
