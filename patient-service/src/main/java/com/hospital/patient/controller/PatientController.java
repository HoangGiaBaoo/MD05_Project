package com.hospital.patient.controller;

import com.hospital.common.api.ApiResponse;
import com.hospital.common.api.PageResponse;
import com.hospital.common.security.CurrentUser;
import com.hospital.patient.dto.PatientRequest;
import com.hospital.patient.dto.PatientResponse;
import com.hospital.patient.service.PatientService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patients")
@RequiredArgsConstructor
class PatientController {
    private final PatientService patients;

    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    ApiResponse<PatientResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(patients.mine(CurrentUser.of(jwt).id()));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    ApiResponse<PatientResponse> updateMine(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PatientRequest request) {
        return ApiResponse.ok(patients.updateMine(CurrentUser.of(jwt).id(), request));
    }

    @PostMapping
    @PreAuthorize("hasRole('RECEPTIONIST')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<PatientResponse> create(@Valid @RequestBody PatientRequest request) {
        return ApiResponse.ok(patients.createAtDesk(request));
    }

    @GetMapping
    @PreAuthorize("hasRole('RECEPTIONIST')")
    ApiResponse<PageResponse<PatientResponse>> search(@RequestParam(defaultValue = "") @Size(max = 120) String keyword,
                                                      @RequestParam(defaultValue = "0") @Min(0) int page,
                                                      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(patients.search(keyword, PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")))));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    ApiResponse<PatientResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(patients.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    ApiResponse<PatientResponse> update(@PathVariable UUID id, @Valid @RequestBody PatientRequest request) {
        return ApiResponse.ok(patients.update(id, request));
    }
}
