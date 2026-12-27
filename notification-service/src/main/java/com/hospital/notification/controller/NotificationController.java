package com.hospital.notification.controller;

import com.hospital.common.api.ApiResponse;
import com.hospital.common.api.PageResponse;
import com.hospital.common.security.CurrentUser;
import com.hospital.notification.dto.NotificationResponse;
import com.hospital.notification.service.NotificationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
class NotificationController {
    private final NotificationService notifications;

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<PageResponse<NotificationResponse>> mine(@AuthenticationPrincipal Jwt jwt,
                                                         @RequestParam(defaultValue = "false") boolean unread,
                                                         @RequestParam(defaultValue = "0") @Min(0) int page,
                                                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(notifications.mine(CurrentUser.of(jwt).id(), unread, page, size));
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<NotificationResponse> markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ApiResponse.ok(notifications.markRead(CurrentUser.of(jwt).id(), id));
    }
}
