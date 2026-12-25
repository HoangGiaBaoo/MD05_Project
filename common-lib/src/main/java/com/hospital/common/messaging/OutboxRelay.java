package com.hospital.common.messaging;

import com.hospital.common.web.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {
    private static final Duration RETRY_PAUSE = Duration.ofSeconds(5);

    private final OutboxRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;
    private Instant pausedUntil = Instant.EPOCH;

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:500}")
    @Transactional
    public void publishPending() {
        if (clock.instant().isBefore(pausedUntil)) return;
        for (OutboxEvent e : repository.lockBatch(50)) {
            try {
                // Chờ Kafka xác nhận đã lưu rồi mới đánh dấu: đánh dấu trước mà Kafka lỗi là mất event.
                kafka.send(toRecord(e)).get(7, TimeUnit.SECONDS);
                e.markPublished(clock.instant());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("Outbox publish failed eventId={} type={}: {}", e.getId(), e.getEventType(), ex.toString());
                pausedUntil = clock.instant().plus(RETRY_PAUSE);
                return;   // giữ thứ tự: dừng lô, lát sau thử lại từ event này
            }
        }
    }

    private static ProducerRecord<String, String> toRecord(OutboxEvent e) {
        var message = new ProducerRecord<>(EventTopics.of(e.getEventType()), e.getAggregateId(), e.getPayload());
        message.headers().add(EventTopics.ID_HEADER, bytes(e.getId().toString()))
                .add(EventTopics.TYPE_HEADER, bytes(e.getEventType()))
                .add(CorrelationIdFilter.HEADER, bytes(e.getCorrelationId()));
        return message;
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
