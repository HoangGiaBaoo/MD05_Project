package com.hospital.examination.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Không có bệnh nhân, bác sĩ hay giá: ai khám ai lấy từ lịch hẹn, giá do billing-service tính. */
public record CreateExaminationRequest(
        @NotNull(message = "Thiếu lịch hẹn") UUID appointmentId,
        @NotBlank(message = "Vui lòng nhập triệu chứng") @Size(max = 2000, message = "Tối đa 2000 ký tự") String symptoms,
        @NotBlank(message = "Vui lòng nhập chẩn đoán") @Size(max = 2000, message = "Tối đa 2000 ký tự") String diagnosis,
        @NotBlank(message = "Vui lòng nhập kết luận") @Size(max = 2000, message = "Tối đa 2000 ký tự") String conclusion,
        @Size(max = 20, message = "Tối đa 20 dịch vụ") List<@Valid @NotNull(message = "Dịch vụ không hợp lệ") Item> items) {

    public record Item(
            @NotNull(message = "Vui lòng chọn dịch vụ")
            @Pattern(regexp = "[A-Z][A-Z0-9_]{1,29}", message = "Mã dịch vụ không hợp lệ") String code,
            @Min(value = 1, message = "Số lượng từ 1 đến 99") @Max(value = 99, message = "Số lượng từ 1 đến 99") int quantity) {}

    public CreateExaminationRequest {
        items = items == null ? List.of() : items;      // không dùng dịch vụ nào thêm là chuyện bình thường
    }
}
