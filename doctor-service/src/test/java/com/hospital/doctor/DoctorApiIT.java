package com.hospital.doctor;

import com.hospital.common.messaging.EventTopics;
import com.hospital.common.security.JwtIssuer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Gọi qua HTTP thật, với PostgreSQL và Kafka thật. */
@Tag("integration")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"JWT_SECRET=chi-dung-cho-test-chi-dung-cho-test-32", "DOCTOR_DB_PASSWORD=x"})
class DoctorApiIT {
    static final String INTERNAL_MEDICINE = "00000000-0000-4000-8000-000000000101";
    static final String DEMO_DOCTOR = "00000000-0000-4000-8000-000000000021";
    static final LocalDate DAY = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(5);

    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");
    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired JwtIssuer issuer;
    @Autowired JdbcClient jdbc;
    @Autowired ConsumerFactory<String, String> consumers;
    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.create("http://localhost:" + port);
    }

    @Test
    void timBacSiTheoChuyenKhoaVaTheoTen() {
        String id = newDoctor("Bác sĩ Đỗ Văn Tìm");
        String patient = token("PATIENT", UUID.randomUUID());

        assertThat(get("/api/v1/doctors?size=100", patient).raw()).contains(id, DEMO_DOCTOR);
        var bySpecialty = get("/api/v1/doctors?size=100&specialtyId=" + INTERNAL_MEDICINE, patient);
        assertThat(bySpecialty.body().at("/data/items")).isNotEmpty()
                .allMatch(d -> d.at("/specialty/id").asString().equals(INTERNAL_MEDICINE));
        assertThat(get("/api/v1/doctors?keyword=đỗ văn", patient).text("/data/items/0/id")).isEqualTo(id);
        assertThat(get("/api/v1/doctors/" + id, patient).text("/data/specialty/name")).isEqualTo("Nội tổng quát");
        assertThat(get("/api/v1/doctors/" + UUID.randomUUID(), patient).status()).isEqualTo(404);
        assertThat(get("/api/v1/specialties", patient).body().at("/data")).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void trungMaHoacTrungBacSiThiBao409() {
        String admin = token("ADMIN", UUID.randomUUID());
        assertThat(call(HttpMethod.POST, "/api/v1/specialties", admin, Map.of("code", "NHI", "name", "Trùng")).code()).isEqualTo("DUPLICATE_RESOURCE");
        assertThat(call(HttpMethod.POST, "/api/v1/doctors", admin, doctor(DEMO_DOCTOR, "Trùng")).code()).isEqualTo("DUPLICATE_RESOURCE");

        var created = call(HttpMethod.POST, "/api/v1/specialties", admin, Map.of("code", "MAT", "name", "Mắt"));
        assertThat(created.status()).isEqualTo(201);
        assertThat(call(HttpMethod.PUT, "/api/v1/specialties/" + created.text("/data/id"), admin, Map.of("code", "NHI", "name", "Mắt")).status())
                .isEqualTo(409);
    }

    @Test
    void chiaKhungGioTheoGioVietNamVaKiemDungNhip() {
        String id = newDoctor("Bác sĩ Khung Giờ");
        var opened = openShift(id, "08:00", "09:50", 30);
        assertThat(opened.status()).isEqualTo(201);
        assertThat(opened.text("/data/startAt")).isEqualTo(DAY + "T01:00:00Z");   // 8 giờ ở Việt Nam

        String service = token("SERVICE", UUID.randomUUID());
        var slots = get("/internal/doctors/" + id + "/slots?date=" + DAY, service);
        assertThat(slots.body().valueStream().map(s -> s.at("/startAt").asString()))
                .containsExactly(DAY + "T01:00:00Z", DAY + "T01:30:00Z", DAY + "T02:00:00Z");

        assertThat(bookable(id, DAY + "T01:30:00Z")).isTrue();
        assertThat(bookable(id, DAY + "T01:15:00Z")).as("lệch nhịp").isFalse();
        assertThat(bookable(id, DAY + "T02:30:00Z")).as("lượt cuối không đủ phút").isFalse();
        assertThat(bookable(id, DAY.plusDays(1) + "T01:30:00Z")).as("ngày không có ca").isFalse();
        assertThat(get("/internal/doctors/" + UUID.randomUUID() + "/slots?date=" + DAY, service).status()).isEqualTo(404);
    }

    /** Lặp 5 lượt: ràng buộc chống chồng giờ của PostgreSQL có thể tự khóa chéo (deadlock), nhưng không phải lượt nào cũng gặp. */
    @RepeatedTest(5)
    void haiNguoiCungThemCaChongGioThiChiMotNguoiDuoc() throws Exception {
        String id = newDoctor("Bác sĩ Chồng Ca");
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tries = IntStream.range(0, 8).mapToObj(i -> pool.submit(() -> {
                gate.await();
                return openShift(id, "08:0" + i, "11:00", 30).status();
            })).toList();
            gate.countDown();
            var statuses = new ArrayList<Integer>();
            for (var t : tries) statuses.add(t.get());
            assertThat(statuses).containsOnly(201, 409).containsOnlyOnce(201);
        }
        assertThat(openShift(id, "11:00", "12:00", 30).status()).as("ca nối tiếp không phải là chồng").isEqualTo(201);
        assertThat(openShift(id, "10:30", "12:00", 30).code()).isEqualTo("DUPLICATE_RESOURCE");
    }

    @Test
    void huyCaThiHetKhungGioVaPhatDungMotEvent() {
        String id = newDoctor("Bác sĩ Hủy Ca");
        String shiftId = openShift(id, "08:00", "10:00", 30).text("/data/id");
        String admin = token("ADMIN", UUID.randomUUID());

        assertThat(call(HttpMethod.POST, "/api/v1/shifts/" + shiftId + "/cancel", admin, null).text("/data/status")).isEqualTo("CANCELLED");
        assertThat(call(HttpMethod.POST, "/api/v1/shifts/" + shiftId + "/cancel", admin, null).code()).isEqualTo("INVALID_STATE");
        assertThat(bookable(id, DAY + "T01:00:00Z")).isFalse();
        assertThat(openShift(id, "08:00", "10:00", 30).status()).as("ca đã hủy không còn chiếm chỗ").isEqualTo(201);

        try (var consumer = consumers.createConsumer("doc-sau", "test")) {
            consumer.subscribe(List.of(EventTopics.DOCTOR));
            var bodies = new ArrayList<String>();
            Awaitility.await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(300)).forEach(m -> {
                    if (id.equals(m.key())) bodies.add(m.value());
                });
                return !bodies.isEmpty();
            });
            var event = json.readTree(bodies.getFirst());
            assertThat(event.at("/startAt").asString()).isEqualTo(DAY + "T01:00:00Z");
            assertThat(event.propertyNames()).containsExactlyInAnyOrder("doctorId", "startAt", "endAt", "cancelledAt");
        }
        assertThat(jdbc.sql("select count(*) from outbox_events where aggregate_id = ?").param(id).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void caSaiGioBiTuChoi() {
        String id = newDoctor("Bác sĩ Sai Giờ");
        assertThat(openShift(id, "10:00", "09:00", 30).code()).isEqualTo("VALIDATION_ERROR");
        assertThat(openShift(id, "10:00", "10:20", 30).code()).as("không đủ một lượt").isEqualTo("VALIDATION_ERROR");
        var past = Map.of("date", DAY.minusDays(10).toString(), "startTime", "08:00", "endTime", "09:00", "slotMinutes", 30);
        assertThat(call(HttpMethod.POST, "/api/v1/doctors/" + id + "/shifts", token("ADMIN", UUID.randomUUID()), past).status()).isEqualTo(400);
        assertThat(get("/api/v1/doctors/" + id + "/shifts?from=2027-01-01&to=2028-01-01", token("ADMIN", UUID.randomUUID())).status()).isEqualTo(400);
    }

    @Test
    void bacSiChiXemDuocCaCuaMinh() {
        String mine = newDoctor("Bác sĩ Của Mình");
        openShift(mine, "08:00", "09:00", 30);
        String me = token("DOCTOR", UUID.fromString(mine));

        assertThat(get("/api/v1/doctors/" + mine + "/shifts", me).body().at("/data")).hasSize(1);
        var other = get("/api/v1/doctors/" + DEMO_DOCTOR + "/shifts", me);
        assertThat(other.status()).isEqualTo(404);
        assertThat(other.raw()).doesNotContain("Demo");
        assertThat(get("/api/v1/doctors/" + mine + "/shifts", token("RECEPTIONIST", UUID.randomUUID())).status()).isEqualTo(200);
    }

    @Test
    void bacSiDemoLuonCoCaDeDat() {
        String admin = token("ADMIN", UUID.randomUUID());
        Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> !get("/api/v1/doctors/" + DEMO_DOCTOR + "/shifts", admin).body().at("/data").isEmpty());
        var shifts = get("/api/v1/doctors/" + DEMO_DOCTOR + "/shifts", admin).body().at("/data");
        assertThat(shifts).hasSize(24)                                    // 14 ngày tới có đúng 2 chủ nhật ⇒ 12 ngày x 2 ca
                .noneMatch(s -> LocalDate.parse(s.at("/date").asString()).getDayOfWeek() == DayOfWeek.SUNDAY);
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/v1/doctors,PATIENT,200", "GET,/api/v1/doctors,SERVICE,403", "GET,/api/v1/doctors,,401",
            "GET,/api/v1/specialties,DOCTOR,200", "POST,/api/v1/specialties,RECEPTIONIST,403",
            "PUT,/api/v1/specialties/" + INTERNAL_MEDICINE + ",PATIENT,403",
            "POST,/api/v1/doctors,RECEPTIONIST,403", "PUT,/api/v1/doctors/" + DEMO_DOCTOR + ",DOCTOR,403",
            "GET,/api/v1/doctors/" + DEMO_DOCTOR + "/shifts,PATIENT,403", "GET,/api/v1/doctors/" + DEMO_DOCTOR + "/shifts,,401",
            "POST,/api/v1/doctors/" + DEMO_DOCTOR + "/shifts,DOCTOR,403",
            "POST,/api/v1/shifts/" + DEMO_DOCTOR + "/cancel,RECEPTIONIST,403",
            "GET,/internal/doctors/" + DEMO_DOCTOR + "/slots?date=2027-01-11,ADMIN,403"})
    void maTranQuyen(String method, String path, String role, int expected) {
        String token = role == null ? null : token(role, UUID.randomUUID());
        Object body = "GET".equals(method) ? null : bodyFor(path);
        assertThat(call(HttpMethod.valueOf(method), path, token, body).status()).isEqualTo(expected);
    }

    // --- tiện ích

    record Result(int status, String raw, JsonNode body) {
        String text(String pointer) { return body.at(pointer).asString(); }

        String code() { return text("/code"); }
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

    private Result get(String path, String token) {
        return call(HttpMethod.GET, path, token, null);
    }

    private String token(String role, UUID userId) {
        return issuer.issue(userId.toString(), role, Duration.ofMinutes(5)).value();
    }

    private String newDoctor(String name) {
        String id = UUID.randomUUID().toString();
        assertThat(call(HttpMethod.POST, "/api/v1/doctors", token("ADMIN", UUID.randomUUID()), doctor(id, name)).status()).isEqualTo(201);
        return id;
    }

    private Result openShift(String doctorId, String from, String to, int minutes) {
        return call(HttpMethod.POST, "/api/v1/doctors/" + doctorId + "/shifts", token("ADMIN", UUID.randomUUID()),
                Map.of("date", DAY.toString(), "startTime", from, "endTime", to, "slotMinutes", minutes));
    }

    private boolean bookable(String doctorId, String startAt) {
        var check = get("/internal/doctors/" + doctorId + "/slot?startAt=" + startAt, token("SERVICE", UUID.randomUUID()));
        assertThat(check.status()).isEqualTo(200);
        return check.body().at("/bookable").asBoolean();
    }

    private static Map<String, Object> doctor(String id, String name) {
        return Map.of("userId", id, "fullName", name, "specialtyId", INTERNAL_MEDICINE);
    }

    private static Object bodyFor(String path) {
        if (path.contains("specialties")) return Map.of("code", "XX", "name", "X");
        if (path.contains("shifts")) return Map.of("date", DAY.toString(), "startTime", "08:00", "endTime", "09:00", "slotMinutes", 30);
        return doctor(UUID.randomUUID().toString(), "X");
    }
}
