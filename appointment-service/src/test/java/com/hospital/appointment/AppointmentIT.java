package com.hospital.appointment;

import com.hospital.appointment.repository.AppointmentRepository;
import com.hospital.appointment.service.BookingService;
import com.hospital.common.security.JwtIssuer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Nền chung của các integration test: PostgreSQL và Kafka thật, khởi động một lần cho cả ba lớp. doctor-service và
 * patient-service là một HttpServer giả, nên Feign client chạy thật từ đầu tới cuối: đường dẫn, định dạng ngày giờ, 404, 503.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"JWT_SECRET=chi-dung-cho-test-chi-dung-cho-test-32", "APPOINTMENT_DB_PASSWORD=x"})
abstract class AppointmentIT {
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7-alpine");
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");
    static final HttpServer OTHERS = startOthers();
    static final String UNKNOWN = "ffffffff-ffff-4fff-8fff-ffffffffffff";
    /** Ca giả: ngày nào cũng 8:00–10:00, mỗi lượt 30 phút, tức 01:00Z, 01:30Z, 02:00Z, 02:30Z. */
    static final LocalDate DAY = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(3);
    static volatile boolean othersDown;

    static {
        // Đừng tự viết luồng song song ở đây: lambda của lớp này phải chờ chính khối static này chạy xong ⇒ treo mãi.
        Startables.deepStart(POSTGRES, KAFKA).join();   // Testcontainers tự dọn khi JVM kết thúc
    }

    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired JwtIssuer issuer;
    @Autowired JdbcClient jdbc;
    @Autowired BookingService booking;
    @Autowired AppointmentRepository appointments;
    RestClient http;

    @DynamicPropertySource
    static void others(DynamicPropertyRegistry registry) {
        registry.add("DOCTOR_SERVICE_URL", () -> "http://localhost:" + OTHERS.getAddress().getPort());
        registry.add("PATIENT_SERVICE_URL", () -> "http://localhost:" + OTHERS.getAddress().getPort());
    }

    @BeforeEach
    void setUp() {
        othersDown = false;
        http = RestClient.create("http://localhost:" + port);
    }

    static Instant at(String utcTime) {
        return Instant.parse(DAY + "T" + utcTime + ":00Z");
    }

    // --- gọi API

    record Result(int status, String raw, JsonNode body) {
        String text(String pointer) { return body.at(pointer).asString(); }

        String code() { return text("/code"); }

        String id() { return text("/data/id"); }
    }

    Result call(HttpMethod method, String path, String token, Object body, String... headers) {
        var request = http.method(method).uri(path);
        if (token != null) request.header("Authorization", "Bearer " + token);
        for (int i = 0; i < headers.length; i += 2) request.header(headers[i], headers[i + 1]);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
        return request.exchange((req, res) -> {
            String raw = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
            return new Result(res.getStatusCode().value(), raw, json.readTree(raw));
        });
    }

    Result get(String path, String token) {
        return call(HttpMethod.GET, path, token, null);
    }

    Result post(String path, String token, Object body) {
        return call(HttpMethod.POST, path, token, body);
    }

    Result book(String token, UUID doctorId, Instant startAt) {
        return call(HttpMethod.POST, "/api/v1/appointments", token, Map.of("doctorId", doctorId, "startAt", startAt),
                "Idempotency-Key", UUID.randomUUID().toString());
    }

    String token(String role, UUID userId) {
        return issuer.issue(userId.toString(), role, Duration.ofMinutes(5)).value();
    }

    long count(String sql, Object param) {
        return jdbc.sql(sql).param(param).query(Long.class).single();
    }

    long events(String type, String appointmentId) {
        return jdbc.sql("select count(*) from outbox_events where event_type = ? and aggregate_id = ?")
                .params(type, appointmentId).query(Long.class).single();
    }

    // --- doctor-service và patient-service giả

    private static HttpServer startOthers() {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/", exchange -> {
                String body = answer(exchange.getRequestURI().getPath(), exchange.getRequestURI().getQuery());
                byte[] bytes = String.valueOf(body).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(othersDown ? 503 : body == null ? 404 : 200, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String answer(String path, String query) {
        String id = path.split("/")[3];
        if (UNKNOWN.equals(id)) return null;
        if (path.startsWith("/internal/patients/")) return "{\"id\":\"%s\",\"fullName\":\"Bệnh nhân Giả\"}".formatted(id);
        if (path.endsWith("/slots")) {
            LocalDate date = LocalDate.parse(query.substring("date=".length()));   // sai định dạng ISO là hỏng ngay ở đây
            return Stream.of("01:00", "01:30", "02:00", "02:30").map(t -> Instant.parse(date + "T" + t + ":00Z"))
                    .map(s -> "{\"startAt\":\"%s\",\"endAt\":\"%s\"}".formatted(s, s.plusSeconds(1800)))
                    .collect(Collectors.joining(",", "[", "]"));
        }
        Instant startAt = Instant.parse(query.substring("startAt=".length()));
        boolean bookable = startAt.getEpochSecond() % 1800 == 0;
        return "{\"bookable\":%s,\"startAt\":\"%s\",\"endAt\":\"%s\",\"doctorName\":\"Bác sĩ Giả\"}"
                .formatted(bookable, startAt, startAt.plusSeconds(1800));
    }
}
