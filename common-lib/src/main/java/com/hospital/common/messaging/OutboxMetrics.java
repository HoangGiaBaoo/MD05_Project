package com.hospital.common.messaging;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/** outbox_pending_events: số event chưa gửi được. Tăng mãi nghĩa là Kafka chết. */
@Component
public class OutboxMetrics {
    OutboxMetrics(MeterRegistry registry, OutboxRepository repository) {
        Gauge.builder("outbox.pending.events", repository, OutboxRepository::countByPublishedAtIsNull).register(registry);
    }
}
