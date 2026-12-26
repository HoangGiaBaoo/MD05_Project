package com.hospital.appointment.controller;

import com.hospital.appointment.dto.AppointmentDetailResponse;
import com.hospital.appointment.dto.AppointmentResponse;
import com.hospital.appointment.dto.BookAppointmentRequest;
import com.hospital.appointment.dto.CancelRequest;
import com.hospital.appointment.dto.RescheduleRequest;
import com.hospital.appointment.dto.SlotResponse;
import com.hospital.appointment.entity.AppointmentStatus;
import com.hospital.appointment.service.AppointmentQuery;
import com.hospital.appointment.service.AppointmentWriter;
import com.hospital.appointment.service.BookingService;
import com.hospital.common.api.ApiResponse;
import com.hospital.common.api.PageResponse;
import com.hospital.common.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/appointments")
@RequiredArgsConstructor
class AppointmentController {
    private final BookingService booking;
    private final AppointmentWriter writer;
    private final AppointmentQuery query;

    @GetMapping("/available-slots")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<List<SlotResponse>> availableSlots(@RequestParam UUID doctorId, @RequestParam LocalDate date) {
        return ApiResponse.ok(booking.availableSlots(doctorId, date));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PATIENT','RECEPTIONIST')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<AppointmentResponse> book(@AuthenticationPrincipal Jwt jwt,
                                          @RequestHeader("Idempotency-Key") @Size(min = 8, max = 80) String idempotencyKey,
                                          @Valid @RequestBody BookAppointmentRequest request) {
        return ApiResponse.ok(booking.book(CurrentUser.of(jwt), idempotencyKey, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST')")
    ApiResponse<PageResponse<AppointmentResponse>> search(@AuthenticationPrincipal Jwt jwt,
                                                          @RequestParam(required = false) AppointmentStatus status,
                                                          @RequestParam(required = false) LocalDate from,
                                                          @RequestParam(required = false) LocalDate to,
                                                          @RequestParam(defaultValue = "0") @Min(0) int page,
                                                          @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(query.search(CurrentUser.of(jwt), status, from, to, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST')")
    ApiResponse<AppointmentDetailResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ApiResponse.ok(query.get(CurrentUser.of(jwt), id));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    ApiResponse<AppointmentResponse> confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ApiResponse.ok(booking.confirm(CurrentUser.of(jwt), id));
    }

    @PostMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('PATIENT','RECEPTIONIST')")
    ApiResponse<AppointmentResponse> reschedule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                                @Valid @RequestBody RescheduleRequest request) {
        return ApiResponse.ok(booking.reschedule(CurrentUser.of(jwt), id, request.startAt()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('PATIENT','RECEPTIONIST')")
    ApiResponse<AppointmentResponse> cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                            @Valid @RequestBody CancelRequest request) {
        return ApiResponse.ok(writer.cancel(CurrentUser.of(jwt), id, request.reason().strip()));
    }

    @PostMapping("/{id}/no-show")
    @PreAuthorize("hasAnyRole('DOCTOR','RECEPTIONIST')")
    ApiResponse<AppointmentResponse> markNoShow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ApiResponse.ok(writer.markNoShow(CurrentUser.of(jwt), id));
    }
}
