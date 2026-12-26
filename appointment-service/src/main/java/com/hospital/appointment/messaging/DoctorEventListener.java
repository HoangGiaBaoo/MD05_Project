package com.hospital.appointment.messaging;

import com.hospital.appointment.service.AppointmentWriter;
import com.hospital.common.messaging.EventConsumer;
import com.hospital.common.messaging.EventTopics;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class DoctorEventListener {
    record ShiftCancelled(UUID doctorId, Instant startAt, Instant endAt, Instant cancelledAt) {}

    private final EventConsumer events;
    private final AppointmentWriter writer;
    private final JsonMapper json;

    @KafkaListener(topics = EventTopics.DOCTOR)
    void on(ConsumerRecord<String, String> message) {
        events.handleOnce(message, (type, body) -> {
            if (!"doctor.shift-cancelled".equals(type)) return;
            var shift = json.readValue(body, ShiftCancelled.class);
            writer.cancelForShift(shift.doctorId(), shift.startAt(), shift.endAt(), shift.cancelledAt());
        });
    }
}
