package com.hospital.notification.messaging;

import com.hospital.common.messaging.EventConsumer;
import com.hospital.common.messaging.EventTopics;
import com.hospital.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RequiredArgsConstructor
class EventListener {
    private final EventConsumer events;
    private final NotificationService notifications;

    @KafkaListener(topics = {EventTopics.APPOINTMENT, EventTopics.EXAMINATION, EventTopics.INVOICE})
    void on(ConsumerRecord<String, String> message) {
        events.handleOnce(message, (type, body) ->
                notifications.send(EventConsumer.idOf(message), type, body, Instant.ofEpochMilli(message.timestamp())));
    }
}
