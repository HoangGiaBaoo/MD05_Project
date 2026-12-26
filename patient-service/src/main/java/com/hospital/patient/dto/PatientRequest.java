package com.hospital.patient.dto;

import com.hospital.patient.entity.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Dùng cho cả bệnh nhân tự sửa lẫn lễ tân tạo tại quầy. Không có trường id: hồ sơ nào được sửa là do token hoặc đường dẫn quyết định. */
public record PatientRequest(
        @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 120, message = "Họ tên tối đa 120 ký tự") String fullName,
        @NotNull(message = "Vui lòng nhập ngày sinh") @PastOrPresent(message = "Ngày sinh không thể ở tương lai") LocalDate dateOfBirth,
        @NotNull(message = "Vui lòng chọn giới tính") Gender gender,
        @NotNull(message = "Vui lòng nhập số điện thoại")
        @Pattern(regexp = "0[0-9]{9}", message = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0") String phone,
        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự") String address) {}
