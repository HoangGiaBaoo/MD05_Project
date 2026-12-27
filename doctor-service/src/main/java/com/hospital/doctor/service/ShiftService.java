package com.hospital.doctor.service;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.messaging.OutboxService;
import com.hospital.common.security.CurrentUser;
import com.hospital.doctor.dto.CreateShiftRequest;
import com.hospital.doctor.dto.ShiftResponse;
import com.hospital.doctor.dto.Slot;
import com.hospital.doctor.dto.SlotCheck;
import com.hospital.doctor.entity.Doctor;
import com.hospital.doctor.entity.ShiftStatus;
import com.hospital.doctor.entity.WorkShift;
import com.hospital.doctor.repository.DoctorRepository;
import com.hospital.doctor.repository.WorkShiftRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class ShiftService {
    record ShiftCancelled(UUID doctorId, Instant startAt, Instant endAt, Instant cancelledAt) {}

    private final WorkShiftRepository shifts;
    private final DoctorRepository doctors;
    private final OutboxService outbox;
    private final Clock clock;
    private final ZoneId zone;
    private final int maxQueryDays;

    ShiftService(WorkShiftRepository shifts, DoctorRepository doctors, OutboxService outbox, Clock clock,
                 @Value("${app.zone}") ZoneId zone, @Value("${app.shifts.max-query-days}") int maxQueryDays) {
        this.shifts = shifts;
        this.doctors = doctors;
        this.outbox = outbox;
        this.clock = clock;
        this.zone = zone;
        this.maxQueryDays = maxQueryDays;
    }

    @Transactional(readOnly = true)
    public List<ShiftResponse> list(CurrentUser caller, UUID doctorId, LocalDate from, LocalDate to) {
        // Bác sĩ chỉ xem lịch của mình. Trả 404 như thể không có, không xác nhận bác sĩ kia tồn tại.
        if (caller.is("DOCTOR") && !caller.id().equals(doctorId)) throw doctorNotFound();
        find(doctorId);
        LocalDate first = from != null ? from : LocalDate.now(clock.withZone(zone));
        LocalDate last = to != null ? to : first.plusDays(30);
        if (last.isBefore(first) || ChronoUnit.DAYS.between(first, last) > maxQueryDays) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Khoảng ngày chưa hợp lệ, xem tối đa " + maxQueryDays + " ngày một lần");
        }
        return shifts.findByDoctorIdAndWorkDateBetweenOrderByStartAt(doctorId, first, last).stream().map(ShiftResponse::of).toList();
    }

    @Transactional
    public ShiftResponse open(UUID doctorId, CreateShiftRequest r) {
        // Thêm ca cho cùng một bác sĩ thì xếp hàng ở đây. Chỉ dựa vào ràng buộc chống chồng giờ thì dữ liệu vẫn đúng, nhưng hai câu insert
        // cùng lúc có thể chờ lẫn nhau: PostgreSQL hủy một câu vì deadlock và người bấm nhận lỗi hệ thống.
        doctors.findByIdForUpdate(doctorId).orElseThrow(ShiftService::doctorNotFound);
        if (Duration.between(r.startTime(), r.endTime()).compareTo(Duration.ofMinutes(r.slotMinutes())) < 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Giờ kết thúc phải sau giờ bắt đầu ít nhất một lượt khám");
        }
        var shift = WorkShift.open(doctorId, r.date(), r.startTime(), r.endTime(), r.slotMinutes(), zone);
        if (!shift.getStartAt().isAfter(clock.instant())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Ca làm việc phải bắt đầu ở tương lai");
        }
        try {
            shifts.saveAndFlush(shift);
        } catch (DataIntegrityViolationException e) {
            // Các ràng buộc khác của bảng đều đã kiểm ở trên; còn lại là chồng giờ.
            if (!String.valueOf(e.getMostSpecificCause().getMessage()).contains("ux_work_shifts_doctor_time")) throw e;
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Bác sĩ đã có ca khác trùng khoảng giờ này");
        }
        log.info("Shift opened shiftId={} doctorId={}", shift.getId(), doctorId);
        return ShiftResponse.of(shift);
    }

    /** Hủy ca và báo cho appointment-service hủy các lịch trong ca. Cùng transaction: không có chuyện ca đã hủy mà không ai được báo. */
    @Transactional
    public ShiftResponse cancel(UUID shiftId) {
        var shift = shifts.findByIdForUpdate(shiftId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy ca làm việc"));
        var now = clock.instant();
        shift.cancel(now);
        outbox.append("doctor.shift-cancelled", shift.getDoctorId(),
                new ShiftCancelled(shift.getDoctorId(), shift.getStartAt(), shift.getEndAt(), now));
        log.info("Shift cancelled shiftId={} doctorId={}", shiftId, shift.getDoctorId());
        return ShiftResponse.of(shift);
    }

    /** Mọi khung giờ của bác sĩ trong một ngày, chưa trừ khung đã có người đặt (appointment-service lo phần đó). */
    @Transactional(readOnly = true)
    public List<Slot> slots(UUID doctorId, LocalDate date) {
        find(doctorId);
        return shifts.findByDoctorIdAndWorkDateAndStatusOrderByStartAt(doctorId, date, ShiftStatus.OPEN).stream()
                .flatMap(s -> SlotGenerator.slots(s.getStartAt(), s.getEndAt(), s.getSlotMinutes()).stream()).toList();
    }

    /** BR-03: giờ này có nằm trong ca đang mở và đúng nhịp chia của ca không. */
    @Transactional(readOnly = true)
    public SlotCheck check(UUID doctorId, Instant startAt) {
        var doctor = find(doctorId);
        return slots(doctorId, LocalDate.ofInstant(startAt, zone)).stream().filter(s -> s.startAt().equals(startAt)).findFirst()
                .map(s -> new SlotCheck(true, s.startAt(), s.endAt(), doctor.getFullName()))
                .orElseGet(() -> new SlotCheck(false, startAt, null, doctor.getFullName()));
    }

    private Doctor find(UUID doctorId) {
        return doctors.findById(doctorId).orElseThrow(ShiftService::doctorNotFound);
    }

    private static BusinessException doctorNotFound() {
        return new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy bác sĩ");
    }
}
