package com.hospital.identity.controller;

import com.hospital.common.api.ApiResponse;
import com.hospital.identity.dto.LoginRequest;
import com.hospital.identity.dto.LoginResponse;
import com.hospital.identity.dto.RegisterRequest;
import com.hospital.identity.dto.UserResponse;
import com.hospital.identity.service.AuthService;
import com.hospital.identity.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Hai endpoint công khai duy nhất của hệ thống, nên không có @PreAuthorize. */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
class AuthController {
    private final AuthService auth;
    private final UserService users;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(users.registerPatient(request));
    }

    @PostMapping("/login")
    ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(auth.login(request));
    }
}
