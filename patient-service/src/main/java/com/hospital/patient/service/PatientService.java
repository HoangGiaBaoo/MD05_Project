package com.hospital.patient.service;

import com.hospital.common.api.PageResponse;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.patient.dto.PatientRequest;
import com.hospital.patient.dto.PatientResponse;
import com.hospital.patient.dto.PatientSummary;
import com.hospital.patient.entity.Patient;
import com.hospital.patient.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PatientService {
    private final PatientRepository patients;
    private final Clock clock;

    /** Hồ sơ của người tự đăng ký: id trùng id tài khoản, nhờ vậy kiểm "của mình" chỉ cần so với token. */
    @Transactional
    public void createFromAccount(UUID userId, String fullName) {
        patients.save(new Patient(userId, fullName, clock.instant()));
        log.info("Patient profile created patientId={} source=registration", userId);
    }

    /** Lễ tân tạo cho người chưa có tài khoản: id mới, không ứng với tài khoản nào. */
    @Transactional
    public PatientResponse createAtDesk(PatientRequest request) {
        var patient = new Patient(UUID.randomUUID(), request.fullName().strip(), clock.instant());
        apply(patient, request);
        patients.save(patient);
        log.info("Patient profile created patientId={} source=desk", patient.getId());
        return PatientResponse.of(patient);
    }

    /** Hồ sơ do event tạo ra, chậm hơn lúc đăng ký một chút: bảo người dùng chờ, đừng báo "không tìm thấy". */
    @Transactional(readOnly = true)
    public PatientResponse mine(UUID userId) {
        return PatientResponse.of(find(userId, "Hồ sơ của bạn đang được tạo, vui lòng thử lại sau vài giây"));
    }

    @Transactional
    public PatientResponse updateMine(UUID userId, PatientRequest request) {
        return update(find(userId, "Hồ sơ của bạn đang được tạo, vui lòng thử lại sau vài giây"), request);
    }

    @Transactional(readOnly = true)
    public PatientResponse get(UUID id) {
        return PatientResponse.of(find(id, "Không tìm thấy hồ sơ bệnh nhân"));
    }

    @Transactional
    public PatientResponse update(UUID id, PatientRequest request) {
        return update(find(id, "Không tìm thấy hồ sơ bệnh nhân"), request);
    }

    @Transactional(readOnly = true)
    public PageResponse<PatientResponse> search(String keyword, Pageable pageable) {
        return PageResponse.of(patients.search(likePattern(keyword), pageable), PatientResponse::of);
    }

    @Transactional(readOnly = true)
    public PatientSummary summary(UUID id) {
        var patient = find(id, "Không tìm thấy hồ sơ bệnh nhân");
        return new PatientSummary(patient.getId(), patient.getFullName());
    }

    private Patient find(UUID id, String notFoundMessage) {
        return patients.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, notFoundMessage));
    }

    private static PatientResponse update(Patient patient, PatientRequest request) {
        apply(patient, request);
        log.info("Patient profile updated patientId={}", patient.getId());
        return PatientResponse.of(patient);
    }

    private static void apply(Patient patient, PatientRequest r) {
        patient.update(r.fullName().strip(), r.dateOfBirth(), r.gender(), r.phone(), r.address() == null ? null : r.address().strip());
    }

    /** Gõ "%" hay "_" là tìm đúng ký tự đó, không phải "mọi thứ". */
    static String likePattern(String keyword) {
        String escaped = keyword.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
