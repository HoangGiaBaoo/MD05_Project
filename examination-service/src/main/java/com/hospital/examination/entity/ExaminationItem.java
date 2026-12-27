package com.hospital.examination.entity;

import jakarta.persistence.Embeddable;

/** Một dịch vụ đã thực hiện. Chỉ có mã và số lượng: tên và giá là việc của billing-service. */
@Embeddable
public record ExaminationItem(String code, int quantity) {}
