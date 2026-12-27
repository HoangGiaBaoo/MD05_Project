package com.hospital.examination.controller;

import com.hospital.common.api.ApiResponse;
import com.hospital.common.api.PageResponse;
import com.hospital.common.security.CurrentUser;
import com.hospital.examination.dto.CreateExaminationRequest;
import com.hospital.examination.dto.ExaminationDetailResponse;
import com.hospital.examination.dto.ExaminationResponse;
import com.hospital.examination.service.ExaminationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/examinations")
@RequiredArgsConstructor
class ExaminationController {
    private final ExaminationService examinations;

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<ExaminationDetailResponse> record(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateExaminationRequest request) {
        return ApiResponse.ok(examinations.record(CurrentUser.of(jwt), request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    ApiResponse<PageResponse<ExaminationResponse>> mine(@AuthenticationPrincipal Jwt jwt,
                                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(examinations.mine(CurrentUser.of(jwt), page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    ApiResponse<ExaminationDetailResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ApiResponse.ok(examinations.get(CurrentUser.of(jwt), id));
    }
}
