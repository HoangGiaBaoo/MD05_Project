package com.hospital.common.messaging;

import com.hospital.common.web.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxService {
    private final OutboxRepository repository;
    private final JsonMapper json;
    private final Clock clock;

    /** MANDATORY: bắt buộc nằm trong transaction nghiệp vụ, để dữ liệu và event cùng được lưu hoặc cùng mất. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String eventType, Object aggregateId, Object payload) {
        // Việc chạy nền (seed, hẹn giờ) không có request nào: sinh mã mới để vẫn lần theo được event.
        String correlationId = Objects.requireNonNullElseGet(MDC.get(CorrelationIdFilter.MDC_KEY), () -> UUID.randomUUID().toString());
        repository.save(OutboxEvent.builder()
                .id(UUID.randomUUID()).eventType(eventType).aggregateId(aggregateId.toString())
                .correlationId(correlationId)
                .payload(json.writeValueAsString(payload)).occurredAt(clock.instant()).build());
    }
}
