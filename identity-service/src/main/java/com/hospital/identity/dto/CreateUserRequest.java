package com.hospital.identity.dto;

import com.hospital.identity.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 120, message = "Họ tên tối đa 120 ký tự") String fullName,
        @NotBlank(message = "Vui lòng nhập email") @Email(message = "Email chưa đúng định dạng")
        @Size(max = 120, message = "Email tối đa 120 ký tự") String email,
        @NotNull(message = "Vui lòng nhập mật khẩu")
        @Pattern(regexp = RegisterRequest.PASSWORD, message = RegisterRequest.PASSWORD_MESSAGE) String password,
        @NotNull(message = "Vui lòng chọn vai trò") Role role) {}
