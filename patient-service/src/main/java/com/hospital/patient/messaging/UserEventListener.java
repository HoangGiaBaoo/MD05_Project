package com.hospital.patient.messaging;

import com.hospital.common.messaging.EventConsumer;
import com.hospital.common.messaging.EventTopics;
import com.hospital.patient.client.IdentityClient;
import com.hospital.patient.service.PatientService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/** Có người đăng ký ⇒ tạo hồ sơ hành chính. Event chỉ có id, họ tên phải hỏi lại identity-service. */
@Component
@RequiredArgsConstructor
class UserEventListener {
    record PatientRegistered(UUID userId) {}

    private final EventConsumer events;
    private final IdentityClient identity;
    private final PatientService patients;
    private final JsonMapper json;

    @KafkaListener(topics = EventTopics.USER)
    void on(ConsumerRecord<String, String> message) {
        events.askThenHandleOnce(message, this::account, account -> patients.createFromAccount(account.id(), account.fullName()));
    }

    private IdentityClient.Account account(String type, String body) {
        if (!"user.patient-registered".equals(type)) return null;
        return identity.findUser(json.readValue(body, PatientRegistered.class).userId()).orElseThrow();
    }
}
