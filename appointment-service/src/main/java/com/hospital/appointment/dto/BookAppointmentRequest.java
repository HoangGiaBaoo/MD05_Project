package com.hospital.appointment.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

/** patientId chỉ có nghĩa khi lễ tân đặt hộ. Bệnh nhân có gửi lên cũng bị bỏ qua: người đặt là chủ của token. */
public record BookAppointmentRequest(
        @NotNull(message = "Vui lòng chọn bác sĩ") UUID doctorId,
        @NotNull(message = "Vui lòng chọn giờ khám") Instant startAt,
        UUID patientId) {}
