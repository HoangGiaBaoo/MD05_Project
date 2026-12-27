package com.hospital.examination.service;

import com.hospital.common.api.PageResponse;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import com.hospital.examination.client.AppointmentClient;
import com.hospital.examination.dto.CreateExaminationRequest;
import com.hospital.examination.dto.ExaminationDetailResponse;
import com.hospital.examination.dto.ExaminationResponse;
import com.hospital.examination.repository.ExaminationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ExaminationService {
    private final AppointmentClient appointments;
    private final ExaminationRepository examinations;
    private final ExaminationWriter writer;

    /**
     * Cố ý KHÔNG @Transactional: hỏi appointment-service xong mới mở transaction, ở bean khác. Không hỏi billing-service: billing
     * đang chết thì bác sĩ vẫn ghi được kết quả, hóa đơn sẽ có sau khi nó sống lại.
     */
    public ExaminationDetailResponse record(CurrentUser doctor, CreateExaminationRequest request) {
        requireOneLinePerService(request);
        var appointment = appointments.find(request.appointmentId())
                .filter(a -> a.doctorId().equals(doctor.id()))        // BR-07; lịch của bác sĩ khác thì coi như không có
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy lịch hẹn"));
        if (!"CONFIRMED".equals(appointment.status())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "COMPLETED".equals(appointment.status())
                    ? ExaminationWriter.ALREADY_EXAMINED : "Chỉ ghi được kết quả cho lịch hẹn đã được lễ tân xác nhận");
        }
        return writer.save(appointment, request);
    }

    @Transactional(readOnly = true)
    public ExaminationDetailResponse get(CurrentUser caller, UUID id) {
        return ExaminationDetailResponse.of(ExaminationAccess.require(examinations.findById(id), caller));
    }

    /** Lọc theo người gọi ngay trong câu truy vấn. */
    @Transactional(readOnly = true)
    public PageResponse<ExaminationResponse> mine(CurrentUser caller, int page, int size) {
        var newestFirst = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")));
        return PageResponse.of(caller.is("DOCTOR") ? examinations.findByDoctorId(caller.id(), newestFirst)
                : examinations.findByPatientId(caller.id(), newestFirst), ExaminationResponse::of);
    }

    private static void requireOneLinePerService(CreateExaminationRequest request) {
        if (request.items().stream().map(CreateExaminationRequest.Item::code).distinct().count() != request.items().size()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Mỗi dịch vụ chỉ ghi một dòng, dùng nhiều lần thì tăng số lượng");
        }
    }
}
