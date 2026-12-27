package com.hospital.appointment.messaging;

import com.hospital.appointment.service.AppointmentWriter;
import com.hospital.common.messaging.EventConsumer;
import com.hospital.common.messaging.EventTopics;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class ExaminationEventListener {
    record ExaminationCompleted(UUID appointmentId) {}

    private final EventConsumer events;
    private final AppointmentWriter writer;
    private final JsonMapper json;

    @KafkaListener(topics = EventTopics.EXAMINATION)
    void on(ConsumerRecord<String, String> message) {
        events.handleOnce(message, (type, body) -> {
            if ("examination.completed".equals(type)) writer.complete(json.readValue(body, ExaminationCompleted.class).appointmentId());
        });
    }
}
