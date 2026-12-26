package com.hospital.doctor.controller;

import com.hospital.common.api.ApiResponse;
import com.hospital.doctor.dto.SpecialtyRequest;
import com.hospital.doctor.dto.SpecialtyResponse;
import com.hospital.doctor.service.DoctorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/specialties")
@RequiredArgsConstructor
class SpecialtyController {
    private final DoctorService doctors;

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<List<SpecialtyResponse>> list() {
        return ApiResponse.ok(doctors.specialties());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<SpecialtyResponse> create(@Valid @RequestBody SpecialtyRequest request) {
        return ApiResponse.ok(doctors.createSpecialty(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<SpecialtyResponse> update(@PathVariable UUID id, @Valid @RequestBody SpecialtyRequest request) {
        return ApiResponse.ok(doctors.updateSpecialty(id, request));
    }
}
