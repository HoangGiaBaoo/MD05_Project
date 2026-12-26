package com.hospital.identity;

import com.hospital.common.messaging.EventTopics;
import com.hospital.common.security.JwtIssuer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Gọi qua HTTP thật, với PostgreSQL và Kafka thật: kiểm cả Flyway, bộ lọc bảo mật và đường đi của event. */
@Tag("integration")
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "JWT_SECRET=chi-dung-cho-test-chi-dung-cho-test-32", "IDENTITY_DB_PASSWORD=x",
        "DEMO_PASSWORD=" + IdentityApiIT.PASSWORD})
class IdentityApiIT {
    static final String PASSWORD = "Demo@12345";
    static final String ADMIN = "admin@example.com";

    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");
    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

    @LocalServerPort int port;
    @Autowired JdbcClient jdbc;
    @Autowired JsonMapper json;
    @Autowired JwtIssuer issuer;
    @Autowired ConsumerFactory<String, String> consumers;
    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.create("http://localhost:" + port);
    }

    @Test
    void dangKyRoiDangNhapVaXemThongTinCuaMinh() {
        String email = newEmail();
        var created = register(email.toUpperCase(), PASSWORD);
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().at("/data/role").asString()).isEqualTo("PATIENT");

        var login = login(email, PASSWORD);
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.raw()).doesNotContainIgnoringCase("hash").doesNotContain(PASSWORD);

        var me = call(HttpMethod.GET, "/api/v1/users/me", login.token(), null);
        assertThat(me.body().at("/data/email").asString()).isEqualTo(email);
        assertThat(me.body().at("/correlationId").asString()).isNotBlank();
    }

    @Test
    void trungEmailThiBaoTrungVaKhongGhiThemEvent(CapturedOutput log) {
        String email = newEmail();
        register(email, PASSWORD);
        var again = register(email, PASSWORD);

        assertThat(again.status()).isEqualTo(409);
        assertThat(again.code()).isEqualTo("DUPLICATE_RESOURCE");
        assertThat(eventsOf(email)).isEqualTo(1);
        assertThat(log.getAll()).contains("ux_users_email").doesNotContain(email);   // PostgreSQL kèm giá trị trùng trong lỗi
    }

    @Test
    void saiNamLanThiDungMatKhauCungKhongVaoDuocDenKhiAdminMo() {
        String email = newEmail();
        String id = register(email, PASSWORD).body().at("/data/id").asString();
        for (int i = 0; i < 5; i++) assertThat(login(email, "sai-mat-khau").status()).isEqualTo(401);

        var locked = login(email, PASSWORD);
        var unknown = login(newEmail(), PASSWORD);
        assertThat(locked.status()).isEqualTo(401);
        // Email có thật và email không tồn tại phải nhận cùng một câu trả lời.
        assertThat(locked.body().at("/message")).isEqualTo(unknown.body().at("/message"));

        assertThat(changeStatus(id, "ACTIVE").status()).isEqualTo(200);
        assertThat(login(email, PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void thuMatKhauCungLucCungChiDuocNamLan() throws Exception {
        String email = newEmail();
        register(email, PASSWORD);
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(5)) {
            var tries = IntStream.range(0, 5).mapToObj(i -> pool.submit(() -> {
                gate.await();
                return login(email, "sai-mat-khau").status();
            })).toList();
            gate.countDown();
            for (var t : tries) assertThat(t.get()).isEqualTo(401);
        }
        // Nếu hai lần thử cùng đọc failed_logins = 0 thì đếm thiếu và tài khoản chưa bị khóa.
        assertThat(jdbc.sql("select locked_until is not null from users where email = ?").param(email).query(Boolean.class).single()).isTrue();
    }

    @Test
    void adminKhoaTaiKhoanThiKhongDangNhapDuoc() {
        String email = newEmail();
        String id = register(email, PASSWORD).body().at("/data/id").asString();
        changeStatus(id, "LOCKED");

        var login = login(email, PASSWORD);
        assertThat(login.status()).isEqualTo(401);
        assertThat(login.body().at("/message").asString()).contains("quản trị viên");

        String adminId = call(HttpMethod.GET, "/api/v1/users/me", token(ADMIN), null).body().at("/data/id").asString();
        assertThat(changeStatus(adminId, "LOCKED").code()).isEqualTo("INVALID_STATE");
        assertThat(changeStatus(UUID.randomUUID().toString(), "LOCKED").status()).isEqualTo(404);
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/v1/users,ADMIN,200", "GET,/api/v1/users,PATIENT,403", "GET,/api/v1/users,DOCTOR,403",
            "GET,/api/v1/users,RECEPTIONIST,403", "GET,/api/v1/users,SERVICE,403", "GET,/api/v1/users,,401",
            "GET,/api/v1/users/me,SERVICE,403", "GET,/api/v1/users/me,,401", "POST,/api/v1/users,PATIENT,403",
            "PATCH,/api/v1/users/00000000-0000-4000-8000-000000000001/status,PATIENT,403",
            "GET,/internal/gi-do,PATIENT,403", "GET,/internal/gi-do,ADMIN,403", "GET,/internal/gi-do,,401"})
    void maTranQuyen(String method, String path, String role, int expected) {
        String token = role == null ? null : issuer.issue(UUID.randomUUID().toString(), role, Duration.ofMinutes(5)).value();
        Object body = switch (method) {
            case "POST" -> Map.of("fullName", "Demo", "email", newEmail(), "password", PASSWORD, "role", "ADMIN");
            case "PATCH" -> Map.of("status", "LOCKED");
            default -> null;
        };
        var result = call(HttpMethod.valueOf(method), path, token, body);

        assertThat(result.status()).isEqualTo(expected);
        assertThat(result.code()).isEqualTo(Map.of(200, "SUCCESS", 401, "UNAUTHORIZED", 403, "ACCESS_DENIED").get(expected));
    }

    @Test
    void serviceKhacHoiThiChiTraIdVaHoTen() {
        String email = newEmail();
        String id = register(email, PASSWORD).body().at("/data/id").asString();
        String service = issuer.issue("patient-service", "SERVICE", Duration.ofMinutes(1)).value();

        var summary = call(HttpMethod.GET, "/internal/users/" + id, service, null);
        assertThat(summary.body().at("/fullName").asString()).isEqualTo("Bệnh nhân Test");
        assertThat(summary.body().propertyNames()).containsExactlyInAnyOrder("id", "fullName");
        assertThat(call(HttpMethod.GET, "/internal/users/" + UUID.randomUUID(), service, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/internal/users/" + id, token(ADMIN), null).status()).isEqualTo(403);
    }

    @Test
    void adminTaoNhanVienVaLocTheoVaiTro() {
        String email = newEmail();
        var staff = Map.of("fullName", "Bác sĩ Demo", "email", email, "password", PASSWORD, "role", "DOCTOR");
        assertThat(call(HttpMethod.POST, "/api/v1/users", token(ADMIN), staff).status()).isEqualTo(201);
        assertThat(eventsOf(email)).isZero();   // chỉ bệnh nhân mới có hồ sơ hành chính

        var doctors = call(HttpMethod.GET, "/api/v1/users?role=DOCTOR&size=100", token(ADMIN), null);
        assertThat(doctors.body().at("/data/items")).allMatch(u -> u.at("/role").asString().equals("DOCTOR"));
        assertThat(doctors.raw()).contains(email).doesNotContainIgnoringCase("hash");

        var patient = Map.of("fullName", "X", "email", newEmail(), "password", PASSWORD, "role", "PATIENT");
        assertThat(call(HttpMethod.POST, "/api/v1/users", token(ADMIN), patient).status()).isEqualTo(400);
    }

    @Test
    void duLieuSaiThiTra400ChuKhong500() {
        var shortPassword = register(newEmail(), "ngan");
        assertThat(shortPassword.status()).isEqualTo(400);
        assertThat(shortPassword.body().at("/errors/0/field").asString()).isEqualTo("password");
        assertThat(register(newEmail(), "mật-khẩu-có-dấu").status()).isEqualTo(400);
        assertThat(call(HttpMethod.POST, "/api/v1/auth/login", null, "{hong").status()).isEqualTo(400);
        assertThat(call(HttpMethod.GET, "/api/v1/users?role=KHONG_CO", token(ADMIN), null).status()).isEqualTo(400);
        assertThat(call(HttpMethod.GET, "/api/v1/users?size=1000", token(ADMIN), null).status()).isEqualTo(400);
        assertThat(call(HttpMethod.GET, "/api/v1/khong-co", token(ADMIN), null).status()).isEqualTo(404);
    }

    /** patient-service chạy sau vẫn đọc được từ đầu topic, nên ở đây cũng chỉ bắt đầu đọc sau khi đã đăng ký. */
    @Test
    void dangKyThiPhatEventChiChuaId() {
        String email = newEmail();
        String id = call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of("fullName", "Tên Riêng Tư", "email", email, "password", PASSWORD))
                .body().at("/data/id").asString();

        try (var consumer = consumers.createConsumer("doc-sau", "test")) {
            consumer.subscribe(List.of(EventTopics.USER));
            var found = new AtomicReference<ConsumerRecord<String, String>>();
            Awaitility.await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(300)).forEach(m -> {
                    if (id.equals(m.key())) found.set(m);
                });
                return found.get() != null;
            });
            var message = found.get();
            assertThat(message.value()).contains(id).doesNotContain(email).doesNotContain("Tên Riêng Tư");
            assertThat(new String(message.headers().lastHeader(EventTopics.TYPE_HEADER).value(), StandardCharsets.UTF_8))
                    .isEqualTo("user.patient-registered");
            assertThat(message.headers().lastHeader("X-Correlation-Id")).isNotNull();
        }
    }

    // --- tiện ích

    record Result(int status, String raw, JsonNode body) {
        String code() { return body.at("/code").asString(); }

        String token() { return body.at("/data/accessToken").asString(); }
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

    private Result register(String email, String password) {
        return call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of("fullName", "Bệnh nhân Test", "email", email, "password", password));
    }

    private Result login(String email, String password) {
        return call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", email, "password", password));
    }

    private String token(String email) {
        return login(email, PASSWORD).token();
    }

    private Result changeStatus(String id, String status) {
        return call(HttpMethod.PATCH, "/api/v1/users/" + id + "/status", token(ADMIN), Map.of("status", status));
    }

    private static String newEmail() {
        return "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private long eventsOf(String email) {
        return jdbc.sql("select count(*) from outbox_events e join users u on u.id::text = e.aggregate_id where u.email = ?")
                .param(email).query(Long.class).single();
    }
}
