package com.hospital.identity.service;

import java.util.UUID;

/**
 * Payload của event user.patient-registered. Chỉ có id: Kafka giữ message nhiều ngày, không để họ tên và email nằm trong đó.
 * patient-service cần họ tên thì hỏi lại qua REST /internal.
 */
public record PatientRegistered(UUID userId) {
    public static final String TYPE = "user.patient-registered";
}
