package com.hospital.billing.controller;

import com.hospital.billing.dto.InvoiceDetailResponse;
import com.hospital.billing.dto.InvoiceResponse;
import com.hospital.billing.dto.VoidRequest;
import com.hospital.billing.entity.InvoiceStatus;
import com.hospital.billing.service.InvoiceService;
import com.hospital.common.api.ApiResponse;
import com.hospital.common.api.PageResponse;
import com.hospital.common.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
class InvoiceController {
    private final InvoiceService invoices;

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT','RECEPTIONIST','ADMIN')")
    ApiResponse<PageResponse<InvoiceResponse>> search(@AuthenticationPrincipal Jwt jwt,
                                                      @RequestParam(required = false) InvoiceStatus status,
                                                      @RequestParam(defaultValue = "0") @Min(0) int page,
                                                      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(invoices.search(CurrentUser.of(jwt), status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PATIENT','RECEPTIONIST','ADMIN')")
    ApiResponse<InvoiceDetailResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ApiResponse.ok(invoices.get(CurrentUser.of(jwt), id));
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('PATIENT','RECEPTIONIST')")
    ApiResponse<InvoiceDetailResponse> pay(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                           @RequestHeader("Idempotency-Key") @Size(min = 8, max = 80) String idempotencyKey) {
        return ApiResponse.ok(invoices.pay(CurrentUser.of(jwt), id, idempotencyKey));
    }

    @PostMapping("/{id}/void")
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<InvoiceDetailResponse> voidInvoice(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                                   @Valid @RequestBody VoidRequest request) {
        return ApiResponse.ok(invoices.voidInvoice(CurrentUser.of(jwt), id, request.reason().strip()));
    }
}
