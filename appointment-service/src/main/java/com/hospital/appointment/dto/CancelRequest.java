package com.hospital.appointment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelRequest(
        @NotBlank(message = "Vui lòng nhập lý do hủy") @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {}
