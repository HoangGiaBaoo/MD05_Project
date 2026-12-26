package com.hospital.doctor.controller;

import com.hospital.common.api.ApiResponse;
import com.hospital.common.api.PageResponse;
import com.hospital.common.security.CurrentUser;
import com.hospital.doctor.dto.CreateDoctorRequest;
import com.hospital.doctor.dto.CreateShiftRequest;
import com.hospital.doctor.dto.DoctorResponse;
import com.hospital.doctor.dto.ShiftResponse;
import com.hospital.doctor.dto.UpdateDoctorRequest;
import com.hospital.doctor.service.DoctorService;
import com.hospital.doctor.service.ShiftService;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
class DoctorController {
    private final DoctorService doctors;
    private final ShiftService shifts;

    @GetMapping("/doctors")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<PageResponse<DoctorResponse>> search(@RequestParam(required = false) UUID specialtyId,
                                                     @RequestParam(defaultValue = "") @Size(max = 120) String keyword,
                                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(doctors.search(specialtyId, keyword, PageRequest.of(page, size, Sort.by("fullName", "id"))));
    }

    @GetMapping("/doctors/{id}")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<DoctorResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(doctors.get(id));
    }

    @PostMapping("/doctors")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<DoctorResponse> create(@Valid @RequestBody CreateDoctorRequest request) {
        return ApiResponse.ok(doctors.create(request));
    }

    @PutMapping("/doctors/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<DoctorResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateDoctorRequest request) {
        return ApiResponse.ok(doctors.update(id, request));
    }

    @GetMapping("/doctors/{id}/shifts")
    @PreAuthorize("hasAnyRole('DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<List<ShiftResponse>> shifts(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                            @RequestParam(required = false) LocalDate from,
                                            @RequestParam(required = false) LocalDate to) {
        return ApiResponse.ok(shifts.list(CurrentUser.of(jwt), id, from, to));
    }

    @PostMapping("/doctors/{id}/shifts")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<ShiftResponse> openShift(@PathVariable UUID id, @Valid @RequestBody CreateShiftRequest request) {
        return ApiResponse.ok(shifts.open(id, request));
    }

    @PostMapping("/shifts/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<ShiftResponse> cancelShift(@PathVariable UUID id) {
        return ApiResponse.ok(shifts.cancel(id));
    }
}
