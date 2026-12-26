package com.hospital.patient;

import com.hospital.common.messaging.OutboxService;
import com.hospital.common.security.JwtIssuer;
import com.hospital.patient.client.IdentityClient;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

/** Gọi qua HTTP thật, PostgreSQL và Kafka thật; chỉ identity-service là giả lập. */
@Tag("integration")
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"JWT_SECRET=chi-dung-cho-test-chi-dung-cho-test-32", "PATIENT_DB_PASSWORD=x"})
class PatientApiIT {
    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");
    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired JwtIssuer issuer;
    @Autowired OutboxService outbox;
    @Autowired TransactionTemplate tx;
    @MockitoBean IdentityClient identity;
    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.create("http://localhost:" + port);
    }

    @Test
    void dangKyXongThiTuCoHoSoRoiTuBoSungDuoc() {
        UUID userId = registered("Bệnh nhân Test");
        assertThat(call(HttpMethod.GET, "/api/v1/patients/me", token("PATIENT", UUID.randomUUID()), null).status()).isEqualTo(404);

        await(() -> mine(userId).status() == 200);
        assertThat(mine(userId).text("/data/fullName")).isEqualTo("Bệnh nhân Test");

        var updated = call(HttpMethod.PUT, "/api/v1/patients/me", token("PATIENT", userId), profile("Bệnh nhân Đổi Tên", "0900000001"));
        assertThat(updated.status()).isEqualTo(200);
        assertThat(mine(userId).text("/data/phone")).isEqualTo("0900000001");
        assertThat(mine(userId).text("/data/fullName")).isEqualTo("Bệnh nhân Đổi Tên");
    }

    /** identity-service đang khởi động lại đúng lúc có người đăng ký: hồ sơ được tạo muộn chứ không được mất (vào DLT). */
    @Test
    void identityChetThiChoDenKhiSongLai() {
        UUID userId = UUID.randomUUID();
        when(identity.findUser(userId)).thenThrow(new NoFallbackAvailableException("down", new IllegalStateException("down")));
        publishRegistered(userId);
        // Lỗi thường thì sau 1 + 2 + 4 giây là event bị đẩy sang DLT.
        Awaitility.await().during(Duration.ofSeconds(9)).atMost(Duration.ofSeconds(11)).until(() -> mine(userId).status() == 404);

        reset(identity);
        when(identity.findUser(userId)).thenReturn(Optional.of(new IdentityClient.Account(userId, "Đăng ký lúc sự cố")));
        await(() -> mine(userId).status() == 200);
    }

    @Test
    void leTanTaoTimVaSuaHoSo(CapturedOutput log) {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        String name = "Trần Thị Ứng " + UUID.randomUUID().toString().substring(0, 8);
        var created = call(HttpMethod.POST, "/api/v1/patients", desk, profile("  " + name + " ", "0911222333"));
        assertThat(created.status()).isEqualTo(201);
        String id = created.text("/data/id");

        assertThat(search(desk, name.toUpperCase()).text("/data/items/0/id")).as("không phân biệt hoa thường").isEqualTo(id);
        assertThat(search(desk, "0911222333").raw()).contains(id);
        assertThat(search(desk, "%").body().at("/data/totalItems").asInt()).as("% là ký tự thường, không phải mọi thứ").isZero();

        var updated = call(HttpMethod.PUT, "/api/v1/patients/" + id, desk, profile(name, "0911222444"));
        assertThat(updated.text("/data/phone")).isEqualTo("0911222444");
        assertThat(call(HttpMethod.GET, "/api/v1/patients/" + UUID.randomUUID(), desk, null).status()).isEqualTo(404);
        assertThat(log.getAll()).doesNotContain(name).doesNotContain("0911222333");
    }

    @Test
    void duLieuSaiThiChiRaTungTruong() {
        var bad = new HashMap<>(profile(" ", "12345"));
        bad.put("dateOfBirth", "2999-01-01");
        var result = call(HttpMethod.POST, "/api/v1/patients", token("RECEPTIONIST", UUID.randomUUID()), bad);
        assertThat(result.status()).isEqualTo(400);
        assertThat(result.body().at("/errors").valueStream().map(e -> e.at("/field").asString()))
                .containsExactlyInAnyOrder("fullName", "phone", "dateOfBirth");
    }

    @Test
    void serviceKhacChiBietTenKhongBietGiThem() {
        String id = call(HttpMethod.POST, "/api/v1/patients", token("RECEPTIONIST", UUID.randomUUID()), profile("Người Demo", "0922333444"))
                .text("/data/id");
        var summary = call(HttpMethod.GET, "/internal/patients/" + id, token("SERVICE", UUID.randomUUID()), null);
        assertThat(summary.status()).isEqualTo(200);
        assertThat(summary.body().propertyNames()).containsExactlyInAnyOrder("id", "fullName");
        assertThat(call(HttpMethod.GET, "/internal/patients/" + UUID.randomUUID(), token("SERVICE", UUID.randomUUID()), null).status())
                .isEqualTo(404);
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/v1/patients/me,RECEPTIONIST,403", "GET,/api/v1/patients/me,DOCTOR,403", "GET,/api/v1/patients/me,,401",
            "PUT,/api/v1/patients/me,ADMIN,403",
            "GET,/api/v1/patients,RECEPTIONIST,200", "GET,/api/v1/patients,PATIENT,403", "GET,/api/v1/patients,DOCTOR,403",
            "GET,/api/v1/patients,ADMIN,403", "GET,/api/v1/patients,,401", "POST,/api/v1/patients,PATIENT,403",
            "GET,/api/v1/patients/00000000-0000-4000-8000-000000000031,PATIENT,403",
            "PUT,/api/v1/patients/00000000-0000-4000-8000-000000000031,PATIENT,403",
            "GET,/internal/patients/00000000-0000-4000-8000-000000000031,RECEPTIONIST,403"})
    void maTranQuyen(String method, String path, String role, int expected) {
        String token = role == null ? null : token(role, UUID.randomUUID());
        Object body = "GET".equals(method) ? null : profile("Demo", "0900000009");
        assertThat(call(HttpMethod.valueOf(method), path, token, body).status()).isEqualTo(expected);
    }

    // --- tiện ích

    record Result(int status, String raw, JsonNode body) {
        String text(String pointer) { return body.at(pointer).asString(); }
    }

    private Result call(HttpMethod method, String path, String token, Object body) {
        var request = http.method(method).uri(path);
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
        return request.exchange((req, res) -> {
            String raw = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
            return new Result(res.getStatusCode().value(), raw, json.readTree(raw));
        });
    }

    private Result search(String token, String keyword) {
        return http.get().uri(b -> b.path("/api/v1/patients").queryParam("keyword", "{k}").build(keyword))
                .header("Authorization", "Bearer " + token).exchange((req, res) -> {
                    String raw = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    return new Result(res.getStatusCode().value(), raw, json.readTree(raw));
                });
    }

    private Result mine(UUID userId) {
        return call(HttpMethod.GET, "/api/v1/patients/me", token("PATIENT", userId), null);
    }

    private String token(String role, UUID userId) {
        return issuer.issue(userId.toString(), role, Duration.ofMinutes(5)).value();
    }

    private UUID registered(String fullName) {
        UUID userId = UUID.randomUUID();
        when(identity.findUser(userId)).thenReturn(Optional.of(new IdentityClient.Account(userId, fullName)));
        publishRegistered(userId);
        return userId;
    }

    /** Mượn outbox của chính service này để gửi event giống hệt event của identity-service. */
    private void publishRegistered(UUID userId) {
        tx.executeWithoutResult(s -> outbox.append("user.patient-registered", userId, Map.of("userId", userId)));
    }

    private static Map<String, Object> profile(String fullName, String phone) {
        return Map.of("fullName", fullName, "dateOfBirth", "1990-05-20", "gender", "FEMALE", "phone", phone, "address", "1 Đường Demo");
    }

    private static void await(java.util.concurrent.Callable<Boolean> condition) {
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(condition);
    }
}
