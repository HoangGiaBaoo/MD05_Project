package com.hospital.doctor.service;

import com.hospital.common.api.PageResponse;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.doctor.dto.CreateDoctorRequest;
import com.hospital.doctor.dto.DoctorResponse;
import com.hospital.doctor.dto.SpecialtyRequest;
import com.hospital.doctor.dto.SpecialtyResponse;
import com.hospital.doctor.dto.UpdateDoctorRequest;
import com.hospital.doctor.entity.Doctor;
import com.hospital.doctor.entity.Specialty;
import com.hospital.doctor.repository.DoctorRepository;
import com.hospital.doctor.repository.SpecialtyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Danh mục bác sĩ và chuyên khoa. Trùng mã, trùng bác sĩ đều để ràng buộc trong database quyết định. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DoctorService {
    private final DoctorRepository doctors;
    private final SpecialtyRepository specialties;

    @Transactional(readOnly = true)
    public List<SpecialtyResponse> specialties() {
        return specialties.findAll(Sort.by("name")).stream().map(SpecialtyResponse::of).toList();
    }

    @Transactional
    public SpecialtyResponse createSpecialty(SpecialtyRequest r) {
        return save(new Specialty(UUID.randomUUID(), r.code(), r.name().strip()));
    }

    @Transactional
    public SpecialtyResponse updateSpecialty(UUID id, SpecialtyRequest r) {
        var specialty = specialties.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy chuyên khoa"));
        specialty.update(r.code(), r.name().strip());
        return save(specialty);
    }

    @Transactional(readOnly = true)
    public PageResponse<DoctorResponse> search(UUID specialtyId, String keyword, Pageable pageable) {
        return PageResponse.of(doctors.search(specialtyId, likePattern(keyword), pageable), DoctorResponse::of);
    }

    @Transactional(readOnly = true)
    public DoctorResponse get(UUID id) {
        return DoctorResponse.of(find(id));
    }

    @Transactional
    public DoctorResponse create(CreateDoctorRequest r) {
        var doctor = new Doctor(r.userId());
        doctor.update(r.fullName().strip(), specialty(r.specialtyId()), r.description());
        try {
            doctors.saveAndFlush(doctor);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Tài khoản này đã có hồ sơ bác sĩ");
        }
        log.info("Doctor created doctorId={}", doctor.getId());
        return DoctorResponse.of(doctor);
    }

    @Transactional
    public DoctorResponse update(UUID id, UpdateDoctorRequest r) {
        var doctor = find(id);
        doctor.update(r.fullName().strip(), specialty(r.specialtyId()), r.description());
        return DoctorResponse.of(doctor);
    }

    private SpecialtyResponse save(Specialty specialty) {
        try {
            return SpecialtyResponse.of(specialties.saveAndFlush(specialty));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Mã chuyên khoa này đã có, vui lòng chọn mã khác");
        }
    }

    private Doctor find(UUID id) {
        return doctors.findWithSpecialtyById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy bác sĩ"));
    }

    private Specialty specialty(UUID id) {
        return specialties.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION_ERROR, "Chuyên khoa đã chọn không tồn tại"));
    }

    /** Gõ "%" hay "_" là tìm đúng ký tự đó, không phải "mọi thứ". */
    private static String likePattern(String keyword) {
        String escaped = keyword.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
