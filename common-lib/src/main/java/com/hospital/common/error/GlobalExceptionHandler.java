package com.hospital.common.error;

import com.hospital.common.api.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> business(BusinessException e) {
        return body(e.getCode(), e.getMessage(), null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> invalid(MethodArgumentNotValidException e) {
        var errors = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ApiResponse.FieldError(f.getField(), f.getDefaultMessage())).toList();
        return body(ErrorCode.VALIDATION_ERROR, "Dữ liệu gửi lên chưa hợp lệ", errors);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> denied(AccessDeniedException e) {
        return body(ErrorCode.ACCESS_DENIED, "Bạn không có quyền thực hiện thao tác này", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> noRoute(NoResourceFoundException e) {
        return body(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy", null);
    }

    /** Method nào có thêm ràng buộc trên header hay tham số thì Spring báo cả lỗi của body bằng exception này, không phải cái ở trên. */
    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> invalidArguments(HandlerMethodValidationException e) {
        var errors = e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream().map(error -> new ApiResponse.FieldError(
                        error instanceof FieldError field ? field.getField() : result.getMethodParameter().getParameterName(),
                        error.getDefaultMessage()))).toList();
        return body(ErrorCode.VALIDATION_ERROR, "Dữ liệu gửi lên chưa hợp lệ", errors);
    }

    /** JSON hỏng, sai kiểu tham số, thiếu tham số: lỗi của người gọi, không phải lỗi hệ thống. */
    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class,
            ServletRequestBindingException.class})
    ResponseEntity<ApiResponse<Void>> unreadable(Exception e) {
        return body(ErrorCode.VALIDATION_ERROR, "Dữ liệu gửi lên chưa hợp lệ", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> wrongMethod(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(405).body(ApiResponse.error(ErrorCode.VALIDATION_ERROR.name(), "Thao tác không được hỗ trợ", null));
    }

    /** Hai người cùng sửa một bản ghi: người sau phải tải lại, không ghi đè. Gồm cả câu bị PostgreSQL hủy vì chờ khóa lẫn nhau. */
    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> stale(ConcurrencyFailureException e) {
        return body(ErrorCode.INVALID_STATE, "Dữ liệu vừa được người khác thay đổi, vui lòng tải lại", null);
    }

    /** Service phụ thuộc không trả lời: thử lại hết lượt, hoặc mạch đang ngắt. Không trả dữ liệu đoán để "cho qua". */
    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> dependencyDown(NoFallbackAvailableException e) {
        log.warn("Dependency call failed: {}", String.valueOf(e.getCause()));
        return body(ErrorCode.DEPENDENCY_UNAVAILABLE, "Chức năng này tạm thời gián đoạn, vui lòng thử lại sau ít phút", null);
    }

    @ExceptionHandler
    ResponseEntity<ApiResponse<Void>> unexpected(Exception e) {
        log.error("Unhandled exception", e);   // chi tiết chỉ ở log; client nhận correlationId để tra
        return body(ErrorCode.INTERNAL_ERROR, "Hệ thống gặp lỗi, vui lòng thử lại sau", null);
    }

    private static ResponseEntity<ApiResponse<Void>> body(ErrorCode code, String message, List<ApiResponse.FieldError> errors) {
        return ResponseEntity.status(code.getHttpStatus()).body(ApiResponse.error(code.name(), message, errors));
    }
}
