package com.hospital.appointment.entity;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Một bệnh nhân giữ một khung giờ của một bác sĩ. Trạng thái chỉ đổi qua các method dưới đây, không có setter. */
@Entity
@Table(name = "appointments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Appointment {
    @Id
    private UUID id;
    private UUID patientId;      // chỉ lưu ID, không @ManyToOne xuyên service
    private UUID doctorId;
    private String patientName;
    private String doctorName;
    private Instant startAt;
    private Instant endAt;
    @Enumerated(EnumType.STRING)
    private AppointmentStatus status;
    private String cancelReason;
    private Instant slotTakenAt;   // khi đặt, hoặc lần đổi giờ gần nhất
    private Instant examinationStartedAt;
    private Instant createdAt;
    @Version
    private Long version;        // kiểu Long, để null: JPA biết đây là bản ghi mới dù id đã có sẵn

    public static Appointment book(UUID patientId, String patientName, UUID doctorId, String doctorName,
                                   Instant startAt, Instant endAt, Instant now) {
        var a = new Appointment();
        a.id = UUID.randomUUID();
        a.patientId = patientId;
        a.patientName = patientName;
        a.doctorId = doctorId;
        a.doctorName = doctorName;
        a.startAt = startAt;
        a.endAt = endAt;
        a.status = AppointmentStatus.PENDING;
        a.slotTakenAt = now;
        a.createdAt = now;
        return a;
    }

    public void confirm(Instant now) {
        if (!now.isBefore(startAt)) throw new BusinessException(ErrorCode.INVALID_STATE, "Đã tới giờ khám nên không xác nhận được nữa");
        moveTo(AppointmentStatus.CONFIRMED);
    }

    /** Đổi giờ thì phải xác nhận lại. Lịch đang chờ xác nhận vẫn là chờ xác nhận. */
    public void reschedule(Instant newStartAt, Instant newEndAt, Instant now) {
        if (status != AppointmentStatus.PENDING) moveTo(AppointmentStatus.PENDING);
        startAt = newStartAt;
        endAt = newEndAt;
        slotTakenAt = now;
    }

    public void cancel(String reason) {
        moveTo(AppointmentStatus.CANCELLED);
        cancelReason = reason;
    }

    public void markNoShow(Instant now) {
        if (now.isBefore(startAt)) throw new BusinessException(ErrorCode.INVALID_STATE, "Chưa tới giờ khám nên chưa thể đánh dấu không đến");
        moveTo(AppointmentStatus.NO_SHOW);
    }

    /**
     * Giữ lịch lại trước khi examination-service lưu kết quả. Nếu chỉ chờ event báo khám xong thì trong lúc event chưa tới, lịch vẫn
     * hủy được: bệnh nhân có kết quả khám và hóa đơn cho một lịch đã hủy. Gọi lại nhiều lần cũng như một lần.
     */
    public void startExamination(Instant now) {
        if (status == AppointmentStatus.CONFIRMED && examinationStartedAt == null) examinationStartedAt = now;
    }

    public boolean isExaminationStarted() {
        return examinationStartedAt != null;
    }

    public void complete() {
        moveTo(AppointmentStatus.COMPLETED);
    }

    private void moveTo(AppointmentStatus to) {
        if (isExaminationStarted() && to != AppointmentStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "Bác sĩ đã ghi kết quả khám cho lịch hẹn này nên không thay đổi được nữa");
        }
        if (!status.canMoveTo(to)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "Lịch hẹn không còn ở trạng thái cho phép thao tác này");
        }
        status = to;
    }
}
