package com.hospital.doctor.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

/** Ngày giờ theo đồng hồ ở Việt Nam, đúng như người xếp lịch nhìn thấy; server tự đổi sang UTC. */
public record CreateShiftRequest(
        @NotNull(message = "Vui lòng chọn ngày") LocalDate date,
        @NotNull(message = "Vui lòng nhập giờ bắt đầu") LocalTime startTime,
        @NotNull(message = "Vui lòng nhập giờ kết thúc") LocalTime endTime,
        @NotNull(message = "Vui lòng nhập số phút mỗi lượt")
        @Min(value = 5, message = "Mỗi lượt ít nhất 5 phút") @Max(value = 120, message = "Mỗi lượt nhiều nhất 120 phút") Integer slotMinutes) {}
