package com.hospital.appointment.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record RescheduleRequest(@NotNull(message = "Vui lòng chọn giờ khám mới") Instant startAt) {}
