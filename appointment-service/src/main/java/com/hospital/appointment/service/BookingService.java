package com.hospital.appointment.service;

import com.hospital.appointment.client.DoctorClient;
import com.hospital.appointment.client.PatientClient;
import com.hospital.appointment.dto.AppointmentResponse;
import com.hospital.appointment.dto.BookAppointmentRequest;
import com.hospital.appointment.dto.SlotResponse;
import com.hospital.appointment.entity.AppointmentStatus;
import com.hospital.appointment.repository.AppointmentRepository;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Những việc phải hỏi doctor-service hoặc patient-service. Cố ý KHÔNG @Transactional: gọi mạng trong transaction là giữ kết
 * nối database suốt lúc chờ service kia. Hỏi xong mới giao cho AppointmentWriter, là bean khác để @Transactional có tác dụng.
 */
@Service
@RequiredArgsConstructor
public class BookingService {
    private final DoctorClient doctors;
    private final PatientClient patients;
    private final AppointmentRepository appointments;
    private final AppointmentWriter writer;
    private final BookingWindow window;
    private final Clock clock;

    /** Ca làm việc trừ khung đã có người. Chỉ để hiển thị: tới lúc bấm đặt vẫn có thể mất chỗ, khi đó index trong database chặn. */
    public List<SlotResponse> availableSlots(UUID doctorId, LocalDate date) {
        window.check(date);
        var now = clock.instant();
        var slots = doctors.slots(doctorId, date).orElseThrow(BookingService::doctorNotFound).stream()
                .filter(s -> s.startAt().isAfter(now)).toList();
        if (slots.isEmpty()) return List.of();
        var taken = appointments.findTaken(doctorId, slots.stream().map(DoctorClient.Slot::startAt).toList(), AppointmentStatus.HOLDING_SLOT);
        return slots.stream().filter(s -> !taken.contains(s.startAt())).map(s -> new SlotResponse(s.startAt(), s.endAt())).toList();
    }

    public AppointmentResponse book(CurrentUser caller, String idempotencyKey, BookAppointmentRequest request) {
        UUID patientId = patientOf(caller, request);
        var done = writer.alreadyBooked(caller.id(), idempotencyKey, patientId, request.doctorId(), request.startAt());
        if (done.isPresent()) return done.get();

        window.check(request.startAt());
        var patient = patients.find(patientId).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                caller.is("PATIENT") ? "Hồ sơ của bạn đang được tạo, vui lòng thử lại sau vài giây" : "Không tìm thấy hồ sơ bệnh nhân"));
        return writer.book(caller.id(), idempotencyKey, patient, request.doctorId(), bookableSlot(request.doctorId(), request.startAt()));
    }

    public AppointmentResponse reschedule(CurrentUser caller, UUID id, Instant newStartAt) {
        // Kiểm quyền trước khi hỏi ai: người lạ chỉ được biết là "không tìm thấy". Trong transaction sẽ kiểm lại lần nữa.
        var doctorId = AppointmentAccess.require(appointments.findById(id), caller).getDoctorId();
        window.check(newStartAt);
        return writer.reschedule(caller, id, bookableSlot(doctorId, newStartAt));
    }

    /** Hỏi lại doctor-service: ca có thể đã bị hủy đúng lúc bệnh nhân đang đặt. */
    public AppointmentResponse confirm(CurrentUser caller, UUID id) {
        var a = AppointmentAccess.require(appointments.findById(id), caller);
        bookableSlot(a.getDoctorId(), a.getStartAt());
        return writer.confirm(caller, id, a.getStartAt());
    }

    private DoctorClient.SlotCheck bookableSlot(UUID doctorId, Instant startAt) {
        var slot = doctors.checkSlot(doctorId, startAt).orElseThrow(BookingService::doctorNotFound);
        if (!slot.bookable()) throw new BusinessException(ErrorCode.SLOT_NOT_AVAILABLE, "Bác sĩ không làm việc vào khung giờ này");
        return slot;
    }

    private static UUID patientOf(CurrentUser caller, BookAppointmentRequest request) {
        if (caller.is("PATIENT")) return caller.id();
        if (request.patientId() == null) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Vui lòng chọn bệnh nhân");
        return request.patientId();
    }

    private static BusinessException doctorNotFound() {
        return new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy bác sĩ");
    }
}
