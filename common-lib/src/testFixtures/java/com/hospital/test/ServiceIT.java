package com.hospital.test;

import com.hospital.common.messaging.OutboxService;
import com.hospital.common.security.JwtIssuer;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.common.TopicPartition;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Nền chung cho integration test của một service: PostgreSQL và Kafka thật, gọi API qua HTTP thật với token tự ký. */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "JWT_SECRET=chi-dung-cho-test-chi-dung-cho-test-32",
        "EXAMINATION_DB_PASSWORD=x", "BILLING_DB_PASSWORD=x", "NOTIFICATION_DB_PASSWORD=x"})
public abstract class ServiceIT {
    protected static final String ANY = "00000000-0000-4000-8000-000000000099";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7-alpine");
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    static {
        Startables.deepStart(POSTGRES, KAFKA).join();   // Testcontainers tự dọn khi JVM kết thúc
    }

    @LocalServerPort private int port;
    @Autowired protected JsonMapper json;
    @Autowired protected JdbcClient jdbc;
    @Autowired private JwtIssuer issuer;
    @Autowired private OutboxService outbox;
    @Autowired private TransactionTemplate tx;
    private RestClient http;

    @BeforeEach
    void connect() {
        http = RestClient.create("http://localhost:" + port);
    }

    public record Result(int status, String raw, JsonNode body) {
        public String text(String pointer) { return body.at(pointer).asString(); }

        public String code() { return text("/code"); }
    }

    protected Result call(HttpMethod method, String path, String token, Object body, String... headers) {
        var request = http.method(method).uri(path);
        if (token != null) request.header("Authorization", "Bearer " + token);
        for (int i = 0; i < headers.length; i += 2) request.header(headers[i], headers[i + 1]);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
        return request.exchange((req, res) -> {
            String raw = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
            return new Result(res.getStatusCode().value(), raw, json.readTree(raw));
        });
    }

    protected Result get(String path, String token) {
        return call(HttpMethod.GET, path, token, null);
    }

    protected Result post(String path, String token, Object body, String... headers) {
        return call(HttpMethod.POST, path, token, body, headers);
    }

    protected String token(String role, UUID userId) {
        return issuer.issue(userId.toString(), role, Duration.ofMinutes(5)).value();
    }

    /** Mượn outbox của chính service đang test để phát event giống hệt event của service khác, đi qua Kafka thật. */
    protected void publish(String eventType, Object aggregateId, Object payload) {
        tx.executeWithoutResult(s -> outbox.append(eventType, aggregateId, payload));
    }

    /** Kafka giao ít nhất một lần: gửi lại đúng event cũ, cùng eventId. */
    protected void redeliver(String eventType, Object aggregateId) {
        jdbc.sql("update outbox_events set published_at = null where event_type = ? and aggregate_id = ?")
                .params(eventType, aggregateId.toString()).update();
    }

    /**
     * Chờ tới khi service đã đọc hết những gì đang có trong topic. Cần khi muốn chứng minh event giao lặp KHÔNG gây ra gì: không có
     * dấu hiệu nào để chờ, mà chờ vài giây cho chắc thì hôm máy chậm test xanh oan.
     */
    protected void awaitConsumed(String group, String topic) {
        try (var admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> {
                var partitions = admin.describeTopics(List.of(topic)).topicNameValues().get(topic).get().partitions().stream()
                        .map(p -> new TopicPartition(topic, p.partition())).toList();
                var ends = admin.listOffsets(partitions.stream().collect(Collectors.toMap(p -> p, p -> OffsetSpec.latest()))).all().get();
                var read = admin.listConsumerGroupOffsets(group).partitionsToOffsetAndMetadata().get();
                return partitions.stream().allMatch(p -> ends.get(p).offset() == 0
                        || read.get(p) != null && read.get(p).offset() >= ends.get(p).offset());
            });
        }
    }

    protected long count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }
}
