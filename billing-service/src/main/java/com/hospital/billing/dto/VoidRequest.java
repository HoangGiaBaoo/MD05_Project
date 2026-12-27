package com.hospital.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VoidRequest(
        @NotBlank(message = "Vui lòng nhập lý do hủy") @Size(max = 200, message = "Lý do tối đa 200 ký tự") String reason) {}
