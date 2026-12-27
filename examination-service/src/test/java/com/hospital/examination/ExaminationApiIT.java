package com.hospital.examination;

import com.hospital.test.FakeService;
import com.hospital.test.ServiceIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class ExaminationApiIT extends ServiceIT {
    static final FakeService APPOINTMENTS = new FakeService();

    final UUID patientId = UUID.randomUUID();
    final UUID doctorId = UUID.randomUUID();
    final String doctor = "DOCTOR";

    @DynamicPropertySource
    static void others(DynamicPropertyRegistry registry) {
        registry.add("APPOINTMENT_SERVICE_URL", APPOINTMENTS::url);
    }

    @BeforeEach
    void othersUp() {
        APPOINTMENTS.down(false);
    }

    @Test
    void ghiKetQuaRoiBenhNhanXemDuoc(CapturedOutput log) {
        UUID appointmentId = appointment("CONFIRMED");
        var saved = record(appointmentId, Map.of("code", "BLOOD_TEST", "quantity", 2), Map.of("code", "XRAY", "quantity", 1));
        assertThat(saved.status()).isEqualTo(201);
        String id = saved.text("/data/examination/id");

        String patient = token("PATIENT", patientId);
        var seen = get("/api/v1/examinations/" + id, patient);
        assertThat(seen.text("/data/diagnosis")).isEqualTo("Chan-doan-bi-mat");
        assertThat(seen.text("/data/examination/doctorName")).isEqualTo("Bác sĩ Giả");
        assertThat(seen.body().at("/data/items").valueStream().map(i -> i.at("/code").asString() + "x" + i.at("/quantity").asInt()))
                .containsExactlyInAnyOrder("BLOOD_TESTx2", "XRAYx1");
        var list = get("/api/v1/examinations", patient);
        assertThat(list.body().at("/data/totalItems").asInt()).isEqualTo(1);
        assertThat(list.raw()).as("danh sách không kèm nội dung khám").doesNotContain("bi-mat");
        assertThat(get("/api/v1/examinations", token(doctor, doctorId)).body().at("/data/totalItems").asInt()).isEqualTo(1);

        String event = jdbc.sql("select payload from outbox_events where event_type = 'examination.completed' and aggregate_id = ?")
                .param(id).query(String.class).single();
        assertThat(json.readTree(event).propertyNames()).as("BR-13").containsExactlyInAnyOrder(
                "examinationId", "appointmentId", "patientId", "doctorId", "items");
        assertThat(event).contains("BLOOD_TEST").doesNotContain("bi-mat", "Giả");
        assertThat(log.getAll()).doesNotContain("bi-mat", "Bệnh nhân Giả", "Bác sĩ Giả");
        assertThat(APPOINTMENTS.lastAuthorization()).startsWith("Bearer ").isNotEqualTo("Bearer " + token(doctor, doctorId));
    }

    @Test
    void khongDungDichVuNaoVanGhiDuoc() {
        var body = new HashMap<>(request(appointment("CONFIRMED")));
        body.remove("items");
        assertThat(post("/api/v1/examinations", token(doctor, doctorId), body).status()).isEqualTo(201);
    }

    @ParameterizedTest
    @CsvSource({"PENDING", "CANCELLED", "NO_SHOW", "COMPLETED"})
    void lichChuaXacNhanHoacDaXongThiKhongGhiDuoc(String status) {
        UUID appointmentId = appointment(status);
        assertThat(record(appointmentId).code()).isEqualTo("INVALID_STATE");
        assertThat(count("select count(*) from examinations where appointment_id = ?", appointmentId)).isZero();
    }

    @Test
    void lichCuaBacSiKhacThiNhuKhongTonTai() {
        UUID appointmentId = appointment("CONFIRMED");
        var stranger = post("/api/v1/examinations", token(doctor, UUID.randomUUID()), request(appointmentId));
        assertThat(APPOINTMENTS.lastQuery()).as("hỏi bằng danh tính trong token").doesNotContain(doctorId.toString());
        var missing = post("/api/v1/examinations", token(doctor, doctorId), request(UUID.randomUUID()));
        assertThat(stranger.status()).isEqualTo(404);
        assertThat(stranger.text("/message")).isEqualTo(missing.text("/message"));
    }

    /** BR-08: bấm gửi hai lần trong lúc appointment-service vẫn báo CONFIRMED vì event chưa tới nơi. */
    @Test
    void guiCungLucNhieuLanChiCoMotKetQua() throws Exception {
        UUID appointmentId = appointment("CONFIRMED");
        var go = new CountDownLatch(1);
        List<Future<Result>> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) results.add(pool.submit(() -> { go.await(); return record(appointmentId); }));
            go.countDown();
        }
        int created = 0;
        for (var result : results) {
            if (result.get().status() == 201) created++;
            else assertThat(result.get().code()).isEqualTo("INVALID_STATE");
        }
        assertThat(created).isEqualTo(1);
        assertThat(count("select count(*) from outbox_events where payload like ?", "%" + appointmentId + "%")).as("một event").isEqualTo(1);
    }

    @Test
    void appointmentServiceChetThiBaoTamGianDoan() {
        UUID appointmentId = appointment("CONFIRMED");
        APPOINTMENTS.down(true);
        var result = record(appointmentId);
        assertThat(result.status()).isEqualTo(503);
        assertThat(result.code()).isEqualTo("DEPENDENCY_UNAVAILABLE");
        assertThat(count("select count(*) from examinations where appointment_id = ?", appointmentId)).isZero();
    }

    @Test
    void duLieuSaiThiBaoTungTruong() {
        var empty = post("/api/v1/examinations", token(doctor, doctorId), Map.of("symptoms", " "));
        assertThat(empty.body().at("/errors").valueStream().map(e -> e.at("/field").asString()))
                .containsExactlyInAnyOrder("appointmentId", "symptoms", "diagnosis", "conclusion");
        UUID appointmentId = appointment("CONFIRMED");
        assertThat(record(appointmentId, Map.of("code", "XRAY", "quantity", 0)).code()).isEqualTo("VALIDATION_ERROR");
        assertThat(record(appointmentId, Map.of("code", "x'; drop", "quantity", 1)).code()).isEqualTo("VALIDATION_ERROR");
        var twice = record(appointmentId, Map.of("code", "XRAY", "quantity", 1), Map.of("code", "XRAY", "quantity", 2));
        assertThat(twice.code()).isEqualTo("VALIDATION_ERROR");
    }

    /** BR-12: quản trị và lễ tân bị chặn từ vai trò; bệnh nhân và bác sĩ khác nhận 404. */
    @Test
    void nguoiKhacKhongXemDuoc() {
        String path = "/api/v1/examinations/" + record(appointment("CONFIRMED")).text("/data/examination/id");
        for (String role : new String[]{"ADMIN", "RECEPTIONIST"}) assertThat(get(path, token(role, UUID.randomUUID())).status()).isEqualTo(403);
        for (String role : new String[]{"PATIENT", "DOCTOR"}) {
            String stranger = token(role, UUID.randomUUID());
            assertThat(get(path, stranger).status()).isEqualTo(404);
            assertThat(get(path, stranger).text("/message")).isEqualTo(get("/api/v1/examinations/" + ANY, stranger).text("/message"));
            assertThat(get("/api/v1/examinations", stranger).body().at("/data/totalItems").asInt()).isZero();
        }
    }

    @ParameterizedTest
    @CsvSource({"POST,,401", "POST,PATIENT,403", "POST,RECEPTIONIST,403", "POST,ADMIN,403", "POST,SERVICE,403",
            "GET,,401", "GET,RECEPTIONIST,403", "GET,ADMIN,403", "GET,SERVICE,403"})
    void maTranQuyen(String method, String role, int expected) {
        String token = role == null ? null : token(role, UUID.randomUUID());
        Object body = "GET".equals(method) ? null : request(UUID.randomUUID());
        assertThat(call(HttpMethod.valueOf(method), "/api/v1/examinations", token, body).status()).isEqualTo(expected);
    }

    private UUID appointment(String status) {
        UUID id = UUID.randomUUID();
        APPOINTMENTS.answer("/internal/appointments/" + id + "/start-examination", "doctorId=" + doctorId, json.writeValueAsString(Map.of("id", id, "patientId", patientId,
                "patientName", "Bệnh nhân Giả", "doctorId", doctorId, "doctorName", "Bác sĩ Giả",
                "startAt", "2027-01-11T02:00:00Z", "status", status)));
        return id;
    }

    @SafeVarargs
    private Result record(UUID appointmentId, Map<String, Object>... items) {
        var body = new HashMap<>(request(appointmentId));
        body.put("items", List.of(items));
        return post("/api/v1/examinations", token(doctor, doctorId), body);
    }

    private static Map<String, Object> request(UUID appointmentId) {
        return Map.of("appointmentId", appointmentId, "symptoms", "Trieu-chung-bi-mat", "diagnosis", "Chan-doan-bi-mat",
                "conclusion", "Ket-luan-bi-mat", "items", List.of());
    }
}
