package com.hospital.common.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    VALIDATION_ERROR(400), UNAUTHORIZED(401), ACCESS_DENIED(403), RESOURCE_NOT_FOUND(404),
    DUPLICATE_RESOURCE(409), SLOT_ALREADY_BOOKED(409), PATIENT_TIME_CONFLICT(409), SLOT_NOT_AVAILABLE(409),
    TOO_LATE_TO_CHANGE(409), INVALID_STATE(409), IDEMPOTENCY_KEY_REUSED(409),
    DEPENDENCY_UNAVAILABLE(503), INTERNAL_ERROR(500);
    private final int httpStatus;
}
