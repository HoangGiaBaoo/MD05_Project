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
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Phần giống nhau của mọi listener: nối Correlation ID, mở transaction, bỏ qua event đã xử lý. */
@Component
@RequiredArgsConstructor
public class EventConsumer {
    private final ProcessedEvents processed;
    private final TransactionTemplate tx;

    /** handler nhận (loại event, JSON). Ném lỗi thì rollback cả dấu "đã xử lý", nên lần thử lại không bị bỏ qua nhầm. */
    public void handleOnce(ConsumerRecord<String, String> event, BiConsumer<String, String> handler) {
        askThenHandleOnce(event, Event::new, e -> handler.accept(e.type(), e.json()));
    }

    /**
     * Dành cho event phải hỏi service khác rồi mới xử lý được: ask gọi REST khi CHƯA mở transaction, save ghi kết quả
     * trong transaction. ask trả null nghĩa là event không liên quan, bỏ qua.
     */
    public <T> void askThenHandleOnce(ConsumerRecord<String, String> event, BiFunction<String, String, T> ask, Consumer<T> save) {
        MDC.put(CorrelationIdFilter.MDC_KEY, header(event, CorrelationIdFilter.HEADER));
        try {
            UUID eventId = idOf(event);
            T answer = ask.apply(header(event, EventTopics.TYPE_HEADER), event.value());
            if (answer == null) return;
            tx.executeWithoutResult(status -> {
                if (processed.firstTime(eventId)) save.accept(answer);
            });
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    /** Giống nhau ở mọi lần giao lại của cùng một event. */
    public static UUID idOf(ConsumerRecord<?, ?> event) {
        return UUID.fromString(header(event, EventTopics.ID_HEADER));
    }

    private record Event(String type, String json) {}

    private static String header(ConsumerRecord<?, ?> event, String name) {
        var header = event.headers().lastHeader(name);
        if (header == null) throw new IllegalArgumentException("Missing event header " + name);
        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
