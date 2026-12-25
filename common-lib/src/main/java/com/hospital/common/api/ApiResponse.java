package com.hospital.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hospital.common.web.CorrelationIdFilter;
import org.slf4j.MDC;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(String code, String message, T data, List<FieldError> errors, String correlationId) {
    public record FieldError(String field, String message) {}

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("SUCCESS", null, data, null, MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    public static ApiResponse<Void> error(String code, String message, List<FieldError> errors) {
        return new ApiResponse<>(code, message, null, errors, MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}
