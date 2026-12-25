package com.hospital.common.security;

import com.hospital.common.api.ApiResponse;
import com.hospital.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Lỗi xảy ra ở tầng filter không tới được GlobalExceptionHandler, nên tự ghi JSON cùng cấu trúc. */
@Component
@RequiredArgsConstructor
public class JsonSecurityErrors implements AuthenticationEntryPoint, AccessDeniedHandler {
    private final JsonMapper json;

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException e) throws IOException {
        write(res, ErrorCode.UNAUTHORIZED, "Vui lòng đăng nhập lại");
    }

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse res, AccessDeniedException e) throws IOException {
        write(res, ErrorCode.ACCESS_DENIED, "Bạn không có quyền thực hiện thao tác này");
    }

    private void write(HttpServletResponse res, ErrorCode code, String message) throws IOException {
        res.setStatus(code.getHttpStatus());
        res.setContentType("application/json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(json.writeValueAsString(ApiResponse.error(code.name(), message, null)));
    }
}
