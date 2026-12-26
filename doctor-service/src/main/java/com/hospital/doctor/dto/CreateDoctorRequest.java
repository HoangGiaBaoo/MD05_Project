package com.hospital.doctor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateDoctorRequest(
        @NotNull(message = "Vui lòng chọn tài khoản của bác sĩ") UUID userId,
        @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 120, message = "Họ tên tối đa 120 ký tự") String fullName,
        @NotNull(message = "Vui lòng chọn chuyên khoa") UUID specialtyId,
        @Size(max = 500, message = "Giới thiệu tối đa 500 ký tự") String description) {}
