package com.hospital.appointment.service;

import com.hospital.appointment.dto.AppointmentDetailResponse;
import com.hospital.appointment.dto.AppointmentResponse;
import com.hospital.appointment.dto.AppointmentSummary;
import com.hospital.appointment.entity.Appointment;
import com.hospital.appointment.entity.AppointmentStatus;
import com.hospital.appointment.repository.AppointmentHistoryRepository;
import com.hospital.appointment.repository.AppointmentRepository;
import com.hospital.common.api.PageResponse;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AppointmentQuery {
    private final AppointmentRepository appointments;
    private final AppointmentHistoryRepository history;
    @Value("${app.zone}")
    private ZoneId zone;

    @Transactional(readOnly = true)
    public AppointmentDetailResponse get(CurrentUser caller, UUID id) {
        var a = AppointmentAccess.require(appointments.findById(id), caller);
        return AppointmentDetailResponse.of(a, history.findByAppointmentIdOrderByChangedAt(id));
    }

    /** Cho service khác hỏi, nên không kiểm sở hữu: bên gọi tự kiểm theo người dùng của mình. */
    @Transactional(readOnly = true)
    public AppointmentSummary summary(UUID id) {
        return appointments.findById(id).map(AppointmentSummary::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy lịch hẹn"));
    }

    /** Lọc theo người gọi ngay trong câu truy vấn. Có from là đang xem lịch theo ngày nên xếp từ sớm đến muộn; không thì mới nhất trước. */
    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> search(CurrentUser caller, AppointmentStatus status, LocalDate from, LocalDate to, int page, int size) {
        Specification<Appointment> filter = (root, query, cb) -> {
            var all = new ArrayList<Predicate>();
            switch (caller.role()) {
                case "RECEPTIONIST" -> { }
                case "DOCTOR" -> all.add(cb.equal(root.get("doctorId"), caller.id()));
                default -> all.add(cb.equal(root.get("patientId"), caller.id()));
            }
            if (status != null) all.add(cb.equal(root.get("status"), status));
            if (from != null) all.add(cb.greaterThanOrEqualTo(root.get("startAt"), startOf(from)));
            if (to != null) all.add(cb.lessThan(root.get("startAt"), startOf(to.plusDays(1))));
            return cb.and(all.toArray(Predicate[]::new));
        };
        var byTime = from == null ? Sort.by("startAt").descending() : Sort.by("startAt");
        return PageResponse.of(appointments.findAll(filter, PageRequest.of(page, size, byTime.and(Sort.by("id")))), AppointmentResponse::of);
    }

    private Instant startOf(LocalDate date) {
        return date.atStartOfDay(zone).toInstant();
    }
}
