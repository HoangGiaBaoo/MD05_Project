package com.hospital.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 120, message = "Họ tên tối đa 120 ký tự") String fullName,
        @NotBlank(message = "Vui lòng nhập email") @Email(message = "Email chưa đúng định dạng")
        @Size(max = 120, message = "Email tối đa 120 ký tự") String email,
        @NotNull(message = "Vui lòng nhập mật khẩu") @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String password) {

    /** Chỉ ký tự ASCII: BCrypt giới hạn 72 byte, chữ có dấu chiếm 2–3 byte nên đếm ký tự là đếm sai. */
    public static final String PASSWORD = "[\\x21-\\x7E]{8,72}";
    public static final String PASSWORD_MESSAGE = "Mật khẩu từ 8 đến 72 ký tự, không dấu và không có khoảng trắng";
}
