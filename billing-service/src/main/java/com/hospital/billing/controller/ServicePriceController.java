package com.hospital.billing.controller;

import com.hospital.billing.dto.CreateServicePriceRequest;
import com.hospital.billing.dto.ServicePriceResponse;
import com.hospital.billing.dto.UpdateServicePriceRequest;
import com.hospital.billing.service.ServicePriceService;
import com.hospital.common.api.ApiResponse;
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

@RestController
@RequestMapping("/api/v1/service-prices")
@RequiredArgsConstructor
class ServicePriceController {
    private final ServicePriceService prices;

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')")
    ApiResponse<List<ServicePriceResponse>> list() {
        return ApiResponse.ok(prices.all());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<ServicePriceResponse> create(@Valid @RequestBody CreateServicePriceRequest request) {
        return ApiResponse.ok(prices.create(request));
    }

    @PutMapping("/{code}")
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<ServicePriceResponse> update(@PathVariable String code, @Valid @RequestBody UpdateServicePriceRequest request) {
        return ApiResponse.ok(prices.update(code, request));
    }
}
