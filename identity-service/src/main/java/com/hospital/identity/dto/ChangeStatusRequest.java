package com.hospital.identity.dto;

import com.hospital.identity.entity.UserStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeStatusRequest(@NotNull(message = "Vui lòng chọn trạng thái") UserStatus status) {}
