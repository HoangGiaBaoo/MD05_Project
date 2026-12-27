package com.hospital.billing.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateServicePriceRequest(
        @NotNull(message = "Vui lòng nhập mã dịch vụ")
        @Pattern(regexp = "[A-Z][A-Z0-9_]{1,29}", message = "Mã gồm chữ in hoa không dấu, số và gạch dưới, 2–30 ký tự") String code,
        @NotBlank(message = "Vui lòng nhập tên dịch vụ") @Size(max = 100, message = "Tên tối đa 100 ký tự") String name,
        @NotNull(message = "Vui lòng nhập đơn giá") @Positive(message = "Đơn giá phải lớn hơn 0")
        @Digits(integer = 9, fraction = 0, message = "Đơn giá là số đồng chẵn, dưới 1 tỷ") BigDecimal unitPrice) {}
