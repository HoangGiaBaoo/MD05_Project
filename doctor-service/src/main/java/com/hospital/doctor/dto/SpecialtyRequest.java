package com.hospital.doctor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SpecialtyRequest(
        @NotNull(message = "Vui lòng nhập mã chuyên khoa")
        @Pattern(regexp = "[A-Z][A-Z0-9_]{1,29}", message = "Mã gồm chữ in hoa không dấu, số và gạch dưới, 2–30 ký tự") String code,
        @NotBlank(message = "Vui lòng nhập tên chuyên khoa") @Size(max = 100, message = "Tên tối đa 100 ký tự") String name) {}
