package com.hospital.identity.dto;

import java.util.UUID;

/** Phần service khác được biết. Không có email, trạng thái khóa. */
public record UserSummary(UUID id, String fullName) {}
