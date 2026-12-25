package com.hospital.common.messaging;

import com.hospital.common.web.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Phần giống nhau của mọi listener: nối Correlation ID, mở transaction, bỏ qua event đã xử lý. */
@Component
@RequiredArgsConstructor
public class EventConsumer {
    private final ProcessedEvents processed;
    private final TransactionTemplate tx;

    /** handler nhận (loại event, JSON). Ném lỗi thì rollback cả dấu "đã xử lý", nên lần thử lại không bị bỏ qua nhầm. */
    public void handleOnce(ConsumerRecord<String, String> event, BiConsumer<String, String> handler) {
        MDC.put(CorrelationIdFilter.MDC_KEY, header(event, CorrelationIdFilter.HEADER));
        try {
            UUID eventId = UUID.fromString(header(event, EventTopics.ID_HEADER));
            tx.executeWithoutResult(status -> {
                if (processed.firstTime(eventId)) handler.accept(header(event, EventTopics.TYPE_HEADER), event.value());
            });
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    private static String header(ConsumerRecord<?, ?> event, String name) {
        var header = event.headers().lastHeader(name);
        if (header == null) throw new IllegalArgumentException("Missing event header " + name);
        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
