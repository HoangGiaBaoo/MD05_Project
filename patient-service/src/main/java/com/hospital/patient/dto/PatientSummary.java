package com.hospital.patient.dto;

import java.util.UUID;

/** Phần duy nhất service khác được biết: có hồ sơ này không, tên là gì. Ngày sinh, SĐT, địa chỉ không ra khỏi patient-service. */
public record PatientSummary(UUID id, String fullName) {}
