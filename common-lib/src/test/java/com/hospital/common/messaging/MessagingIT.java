package com.hospital.common.messaging;

import com.hospital.common.web.CorrelationIdFilter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Các bảo đảm mà mọi service dựa vào: không mất event, không xử lý lặp, event hỏng không chặn event sau. */
@Tag("integration")
@Testcontainers
@SpringBootTest
class MessagingIT {
    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");
    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

    record Received(String type, String json, String correlationId) {}

    static final List<Received> received = new CopyOnWriteArrayList<>();
    static final List<ConsumerRecord<String, String>> deadLetters = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class Listeners {
        @Autowired EventConsumer events;

        @KafkaListener(topics = EventTopics.APPOINTMENT)
        void on(ConsumerRecord<String, String> message) {
            events.handleOnce(message, (type, json) -> {
                if (json.contains("hong")) throw new IllegalStateException("payload hong");
                received.add(new Received(type, json, MDC.get(CorrelationIdFilter.MDC_KEY)));
            });
        }

        @KafkaListener(topics = "demo-service.dlt", groupId = "xem-dlt")
        void dead(ConsumerRecord<String, String> message) {
            deadLetters.add(message);
        }
    }

    @Autowired OutboxService outbox;
    @Autowired OutboxRepository repository;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcClient jdbc;
    @Autowired MeterRegistry metrics;

    @Test
    void eventToiNoiDungThuTuKemCorrelationId() {
        UUID id = UUID.randomUUID();
        MDC.put(CorrelationIdFilter.MDC_KEY, "ma-truy-vet-01");
        try {
            for (String step : List.of("booked", "confirmed", "cancelled")) append("appointment." + step, id);
        } finally {
            MDC.clear();
        }

        await(() -> of(id).size() == 3);
        assertThat(of(id)).extracting(Received::type)
                .containsExactly("appointment.booked", "appointment.confirmed", "appointment.cancelled");
        assertThat(of(id)).extracting(Received::correlationId).containsOnly("ma-truy-vet-01");
    }

    @Test
    void nghiepVuRollbackThiKhongCoEvent() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            outbox.append("appointment.booked", id, Map.of("id", id));
            throw new IllegalStateException("nghiep vu loi");
        })).hasMessage("nghiep vu loi");

        assertThat(rows(id)).isZero();
    }

    @Test
    void giaoLapThiChiXuLyMotLan() {
        UUID id = UUID.randomUUID();
        append("appointment.booked", id);
        await(() -> of(id).size() == 1);

        // Kafka giao lại đúng message cũ (cùng eventId), sau đó là một event mới để biết chắc bản lặp đã đi qua.
        jdbc.sql("update outbox_events set published_at = null where aggregate_id = ?").param(id.toString()).update();
        await(() -> repository.countByPublishedAtIsNull() == 0);
        append("appointment.confirmed", id);

        await(() -> of(id).stream().anyMatch(r -> r.type().equals("appointment.confirmed")));
        assertThat(of(id)).extracting(Received::type).containsExactly("appointment.booked", "appointment.confirmed");
    }

    @Test
    void eventHongVaoDltVaKhongChanEventSau() {
        UUID id = UUID.randomUUID();
        double before = metrics.counter("events.dead.lettered").count();
        tx.executeWithoutResult(s -> outbox.append("appointment.booked", id, Map.of("id", id, "loi", "hong")));
        append("appointment.confirmed", id);   // cùng khóa nên cùng partition, nằm ngay sau event hỏng

        await(() -> of(id).size() == 1);
        assertThat(of(id).getFirst().type()).isEqualTo("appointment.confirmed");
        await(() -> deadLetters.stream().anyMatch(m -> m.key().equals(id.toString())));
        assertThat(metrics.counter("events.dead.lettered").count()).isEqualTo(before + 1);
    }

    /** Đề cương mục 7.7: broker chết thì nghiệp vụ vẫn chạy, sống lại thì event tự tới. */
    @Test
    void kafkaChetRoiSongLaiThiEventVanToi() {
        UUID id = UUID.randomUUID();
        var docker = kafka.getDockerClient();
        docker.pauseContainerCmd(kafka.getContainerId()).exec();
        try {
            append("appointment.booked", id);
            Awaitility.await().during(Duration.ofSeconds(8)).atMost(Duration.ofSeconds(12)).until(() -> pending(id) == 1);
        } finally {
            docker.unpauseContainerCmd(kafka.getContainerId()).exec();
        }

        await(() -> pending(id) == 0 && of(id).size() == 1);
    }

    private void append(String type, UUID id) {
        tx.executeWithoutResult(s -> outbox.append(type, id, Map.of("id", id)));
    }

    private static List<Received> of(UUID id) {
        return received.stream().filter(r -> r.json().contains(id.toString())).toList();
    }

    private long rows(UUID id) {
        return jdbc.sql("select count(*) from outbox_events where aggregate_id = ?").param(id.toString()).query(Long.class).single();
    }

    private long pending(UUID id) {
        return jdbc.sql("select count(*) from outbox_events where aggregate_id = ? and published_at is null")
                .param(id.toString()).query(Long.class).single();
    }

    private static void await(java.util.concurrent.Callable<Boolean> condition) {
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(condition);
    }
}
