package com.hospital.appointment;

import com.hospital.common.messaging.OutboxService;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class AppointmentApiIT extends AppointmentIT {
    static final String ANY = "00000000-0000-4000-8000-000000000099";

    @Autowired OutboxService outbox;
    @Autowired TransactionTemplate tx;

    final UUID doctorId = UUID.randomUUID();
    final UUID patientId = UUID.randomUUID();

    @Test
    void tuTimGioDenKhiDuocXacNhan(CapturedOutput log) {
        String mine = token("PATIENT", patientId);
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        assertThat(freeSlots(mine)).containsExactly(at("01:00").toString(), at("01:30").toString(), at("02:00").toString(), at("02:30").toString());

        var booked = book(mine, doctorId, at("01:30"));
        assertThat(booked.status()).isEqualTo(201);
        assertThat(booked.text("/data/status")).isEqualTo("PENDING");
        assertThat(booked.text("/data/patientId")).isEqualTo(patientId.toString());
        assertThat(freeSlots(mine)).doesNotContain(at("01:30").toString()).hasSize(3);

        assertThat(post("/api/v1/appointments/" + booked.id() + "/confirm", desk, null).text("/data/status")).isEqualTo("CONFIRMED");
        assertThat(post("/api/v1/appointments/" + booked.id() + "/confirm", desk, null).code()).isEqualTo("INVALID_STATE");
        assertThat(get("/api/v1/appointments/" + booked.id(), mine).body().at("/data/history").valueStream().map(h -> h.at("/status").asString()))
                .containsExactly("PENDING", "CONFIRMED");
        assertThat(events("appointment.booked", booked.id())).isEqualTo(1);
        assertThat(events("appointment.confirmed", booked.id())).isEqualTo(1);
        assertThat(count("select count(*) from outbox_events where payload like ?", "%Giả%")).as("event không chứa họ tên").isZero();
        assertThat(log.getAll()).doesNotContain("Bệnh nhân Giả");
    }

    @Test
    void huyThiNhaKhungGioRaNgay() {
        String mine = token("PATIENT", patientId);
        String id = book(mine, doctorId, at("01:00")).id();
        assertThat(post("/api/v1/appointments/" + id + "/cancel", mine, Map.of("reason", " ")).status()).isEqualTo(400);

        var cancelled = post("/api/v1/appointments/" + id + "/cancel", mine, Map.of("reason", "Bận việc"));
        assertThat(cancelled.text("/data/status")).isEqualTo("CANCELLED");
        assertThat(events("appointment.cancelled", id)).isEqualTo(1);
        assertThat(book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:00")).status()).isEqualTo(201);
        assertThat(post("/api/v1/appointments/" + id + "/cancel", mine, Map.of("reason", "Lần nữa")).code()).isEqualTo("INVALID_STATE");
    }

    @Test
    void sapToiGioThiBenhNhanKhongTuHuyDuocConLeTanThiDuoc() {
        String mine = token("PATIENT", patientId);
        String id = book(mine, doctorId, at("01:00")).id();
        moveStart(id, Instant.now().plus(Duration.ofMinutes(90)));

        assertThat(post("/api/v1/appointments/" + id + "/cancel", mine, Map.of("reason", "Bận")).code()).isEqualTo("TOO_LATE_TO_CHANGE");
        assertThat(get("/api/v1/appointments/" + id, mine).text("/data/appointment/status")).as("bị từ chối thì lịch không đổi").isEqualTo("PENDING");
        assertThat(post("/api/v1/appointments/" + id + "/reschedule", mine, Map.of("startAt", at("02:00"))).code()).isEqualTo("TOO_LATE_TO_CHANGE");
        assertThat(post("/api/v1/appointments/" + id + "/cancel", token("RECEPTIONIST", UUID.randomUUID()), Map.of("reason", "Khách gọi điện")).status())
                .isEqualTo(200);
    }

    @Test
    void danhDauKhongDenChiSauGioKhamVaChiBacSiCuaLich() {
        String id = book(token("PATIENT", patientId), doctorId, at("01:00")).id();
        String doctor = token("DOCTOR", doctorId);
        post("/api/v1/appointments/" + id + "/confirm", token("RECEPTIONIST", UUID.randomUUID()), null);

        assertThat(post("/api/v1/appointments/" + id + "/no-show", doctor, null).code()).isEqualTo("INVALID_STATE");
        moveStart(id, Instant.now().minus(Duration.ofMinutes(40)));
        assertThat(post("/api/v1/appointments/" + id + "/no-show", token("DOCTOR", UUID.randomUUID()), null).status()).isEqualTo(404);
        assertThat(post("/api/v1/appointments/" + id + "/no-show", doctor, null).text("/data/status")).isEqualTo("NO_SHOW");
    }

    /** Mạng rớt sau khi server đã ghi: gửi lại phải nhận lịch cũ, kể cả khi doctor-service vừa chết. */
    @Test
    void guiLaiCungKhoaThiNhanLichCuKeCaKhiServiceKiaChet() {
        String mine = token("PATIENT", patientId);
        String key = UUID.randomUUID().toString();
        var request = Map.of("doctorId", doctorId, "startAt", at("01:00"));
        String id = call(HttpMethod.POST, "/api/v1/appointments", mine, request, "Idempotency-Key", key).id();

        othersDown = true;
        assertThat(call(HttpMethod.POST, "/api/v1/appointments", mine, request, "Idempotency-Key", key).id()).isEqualTo(id);
        var other = book(mine, doctorId, at("02:00"));
        assertThat(other.status()).as("yêu cầu mới thì phải chờ service kia sống lại, không đặt tạm").isEqualTo(503);
        assertThat(other.code()).isEqualTo("DEPENDENCY_UNAVAILABLE");

        othersDown = false;
        var changed = Map.of("doctorId", doctorId, "startAt", at("02:00"));
        assertThat(call(HttpMethod.POST, "/api/v1/appointments", mine, changed, "Idempotency-Key", key).code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(post("/api/v1/appointments", mine, request).status()).as("thiếu Idempotency-Key").isEqualTo(400);
        var empty = call(HttpMethod.POST, "/api/v1/appointments", mine, Map.of(), "Idempotency-Key", key);
        assertThat(empty.body().at("/errors").valueStream().map(e -> e.at("/field").asString())).containsExactlyInAnyOrder("doctorId", "startAt");
    }

    @Test
    void leTanDatHoConBenhNhanThiKhongDatChoNguoiKhacDuoc() {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        var forPatient = Map.of("doctorId", doctorId, "startAt", at("01:00"), "patientId", patientId);
        var booked = call(HttpMethod.POST, "/api/v1/appointments", desk, forPatient, "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(booked.text("/data/patientId")).isEqualTo(patientId.toString());
        assertThat(book(desk, doctorId, at("01:30")).code()).as("chưa chọn bệnh nhân").isEqualTo("VALIDATION_ERROR");
        var unknown = Map.of("doctorId", doctorId, "startAt", at("01:30"), "patientId", UNKNOWN);
        assertThat(call(HttpMethod.POST, "/api/v1/appointments", desk, unknown, "Idempotency-Key", UUID.randomUUID().toString()).status()).isEqualTo(404);

        UUID attacker = UUID.randomUUID();
        var forged = Map.of("doctorId", doctorId, "startAt", at("02:00"), "patientId", patientId);
        var own = call(HttpMethod.POST, "/api/v1/appointments", token("PATIENT", attacker), forged, "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(own.text("/data/patientId")).as("patientId trong body bị bỏ qua").isEqualTo(attacker.toString());
    }

    @Test
    void gioSaiThiKhongDatDuoc() {
        String mine = token("PATIENT", patientId);
        assertThat(book(mine, doctorId, at("01:10")).code()).isEqualTo("SLOT_NOT_AVAILABLE");
        assertThat(book(mine, UUID.fromString(UNKNOWN), at("01:00")).status()).isEqualTo(404);
        assertThat(book(mine, doctorId, Instant.now().minusSeconds(60)).code()).isEqualTo("VALIDATION_ERROR");
        assertThat(book(mine, doctorId, at("01:00").plus(Duration.ofDays(40))).code()).isEqualTo("VALIDATION_ERROR");
    }

    /** Kèm giao lặp: Kafka giao lại đúng event đó thì không có thông báo hủy thứ hai. */
    @Test
    void caBiHuyThiHuyMoiLichChuaKhamTrongCa() {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        String inShift = book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:00")).id();
        String confirmed = book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:30")).id();
        String afterShift = book(token("PATIENT", UUID.randomUUID()), doctorId, at("02:00")).id();
        post("/api/v1/appointments/" + confirmed + "/confirm", desk, null);

        shiftCancelled("01:00", "02:00", Instant.now());
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> status(inShift, desk).equals("CANCELLED"));

        assertThat(status(confirmed, desk)).isEqualTo("CANCELLED");
        assertThat(status(afterShift, desk)).as("giờ kết thúc ca không thuộc ca").isEqualTo("PENDING");

        jdbc.sql("update outbox_events set published_at = null where event_type = 'doctor.shift-cancelled' and aggregate_id = ?")
                .param(doctorId.toString()).update();
        shiftCancelled("02:00", "02:30", Instant.now());
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> status(afterShift, desk).equals("CANCELLED"));
        assertThat(events("appointment.cancelled", inShift)).isEqualTo(1);
    }

    /**
     * Kafka chết lúc hủy ca, rồi ca được mở lại và có người đặt. Event tới muộn chỉ được hủy lịch giữ chỗ từ trước khi ca bị
     * hủy; lịch đổi giờ sang đây sau đó cũng là giữ chỗ mới, dù được tạo từ lâu.
     */
    @Test
    void eventHuyCaToiMuonKhongHuyLichDatOCaMoLai() {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        String mine = token("PATIENT", patientId);
        String old = book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:00")).id();
        String moved = book(mine, doctorId, at("02:30")).id();
        Instant cancelledAt = Instant.now();
        post("/api/v1/appointments/" + moved + "/reschedule", mine, Map.of("startAt", at("01:30")));
        String fresh = book(token("PATIENT", UUID.randomUUID()), doctorId, at("02:00")).id();

        shiftCancelled("01:00", "02:30", cancelledAt);
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> status(old, desk).equals("CANCELLED"));
        assertThat(status(moved, desk)).isEqualTo("PENDING");
        assertThat(status(fresh, desk)).isEqualTo("PENDING");
    }

    /** Lịch đã bị hủy thì event không sửa được nó, và lỗi đó không chặn event của các lịch khác. */
    @Test
    void khamXongThiLichChuyenSangDaKham() {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        String done = book(token("PATIENT", patientId), doctorId, at("01:00")).id();
        String cancelled = book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:30")).id();
        post("/api/v1/appointments/" + done + "/confirm", desk, null);
        post("/api/v1/appointments/" + cancelled + "/cancel", desk, Map.of("reason", "Khách gọi điện"));

        UUID sameKey = UUID.randomUUID();
        for (String id : new String[]{cancelled, done}) {
            var payload = Map.of("examinationId", UUID.randomUUID(), "appointmentId", id);
            tx.executeWithoutResult(s -> outbox.append("examination.completed", sameKey, payload));
        }
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> status(done, desk).equals("COMPLETED"));
        assertThat(status(cancelled, desk)).isEqualTo("CANCELLED");
        assertThat(get("/api/v1/appointments/available-slots?doctorId=" + doctorId + "&date=" + DAY, desk).raw())
                .as("khám rồi vẫn giữ khung giờ").doesNotContain(at("01:00").toString()).contains(at("01:30").toString());
    }

    @Test
    void dangGhiKetQuaKhamThiKhongAiHuyDuocNua() {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        String mine = token("PATIENT", patientId);
        String examined = book(mine, doctorId, at("01:00")).id();
        String waiting = book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:30")).id();
        assertThat(startExamination(examined, doctorId).text("/status")).as("chưa xác nhận").isEqualTo("PENDING");
        post("/api/v1/appointments/" + examined + "/confirm", desk, null);

        assertThat(startExamination(examined, UUID.randomUUID()).status()).as("bác sĩ khác").isEqualTo(404);
        assertThat(startExamination(examined, doctorId).text("/status")).isEqualTo("CONFIRMED");
        assertThat(startExamination(examined, doctorId).status()).as("gọi lại vẫn được").isEqualTo(200);

        String path = "/api/v1/appointments/" + examined;
        assertThat(post(path + "/cancel", mine, Map.of("reason", "Đổi ý")).code()).isEqualTo("INVALID_STATE");
        assertThat(post(path + "/cancel", desk, Map.of("reason", "Đổi ý")).code()).isEqualTo("INVALID_STATE");
        assertThat(post(path + "/reschedule", mine, Map.of("startAt", at("02:00"))).code()).isEqualTo("INVALID_STATE");
        shiftCancelled("01:00", "02:00", Instant.now());
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> status(waiting, desk).equals("CANCELLED"));
        assertThat(status(examined, desk)).isEqualTo("CONFIRMED");
        moveStart(examined, Instant.now().minus(Duration.ofMinutes(5)));
        assertThat(post(path + "/no-show", desk, null).code()).isEqualTo("INVALID_STATE");

        tx.executeWithoutResult(s -> outbox.append("examination.completed", UUID.randomUUID(), Map.of("appointmentId", examined)));
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> status(examined, desk).equals("COMPLETED"));
    }

    /** Bác sĩ ghi kết quả và lễ tân hủy cùng lúc: chỉ một bên được, không bao giờ cả hai. */
    @Test
    void ghiKetQuaVaHuyCungLucThiChiMotBenDuoc() throws Exception {
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        for (String time : new String[]{"01:00", "01:30", "02:00", "02:30"}) {
            String id = book(token("PATIENT", UUID.randomUUID()), doctorId, at(time)).id();
            post("/api/v1/appointments/" + id + "/confirm", desk, null);
            var go = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var examine = pool.submit(() -> { go.await(); return startExamination(id, doctorId).text("/status"); });
                var cancel = pool.submit(() -> { go.await(); return post("/api/v1/appointments/" + id + "/cancel", desk, Map.of("reason", "x")).status(); });
                go.countDown();
                assertThat(examine.get().equals("CONFIRMED")).isNotEqualTo(cancel.get() == 200);
            }
        }
    }

    @Test
    void serviceKhacHoiLichHenConNguoiDungThiKhong() {
        String mine = token("PATIENT", patientId);
        String path = "/internal/appointments/" + book(mine, doctorId, at("01:00")).id();
        var summary = get(path, token("SERVICE", UUID.randomUUID()));
        assertThat(summary.body().propertyNames()).containsExactlyInAnyOrder(
                "id", "patientId", "patientName", "doctorId", "doctorName", "startAt", "status");
        assertThat(summary.text("/status")).isEqualTo("PENDING");
        assertThat(get("/internal/appointments/" + ANY, token("SERVICE", UUID.randomUUID())).status()).isEqualTo(404);
        for (String role : new String[]{"PATIENT", "DOCTOR", "RECEPTIONIST", "ADMIN"}) {
            assertThat(get(path, token(role, patientId)).status()).as(role).isEqualTo(403);
            assertThat(post(path + "/start-examination?doctorId=" + doctorId, token(role, doctorId), null).status()).as(role).isEqualTo(403);
        }
    }

    @Test
    void moiNguoiChiThayLichCuaMinh() {
        String mine = token("PATIENT", patientId);
        String id = book(mine, doctorId, at("01:00")).id();
        book(token("PATIENT", UUID.randomUUID()), doctorId, at("01:30"));

        assertThat(get("/api/v1/appointments", mine).body().at("/data/totalItems").asInt()).isEqualTo(1);
        var ofDoctor = get("/api/v1/appointments?from=" + DAY + "&to=" + DAY, token("DOCTOR", doctorId));
        assertThat(ofDoctor.body().at("/data/items").valueStream().map(a -> a.at("/startAt").asString()))
                .containsExactly(at("01:00").toString(), at("01:30").toString());
        assertThat(get("/api/v1/appointments?from=" + DAY.plusDays(1), token("DOCTOR", doctorId)).body().at("/data/totalItems").asInt()).isZero();
        assertThat(get("/api/v1/appointments?status=CANCELLED", mine).body().at("/data/totalItems").asInt()).isZero();
        assertThat(get("/api/v1/appointments?size=100", token("RECEPTIONIST", UUID.randomUUID())).raw()).contains(id);

        for (String stranger : new String[]{token("PATIENT", UUID.randomUUID()), token("DOCTOR", UUID.randomUUID())}) {
            var result = get("/api/v1/appointments/" + id, stranger);
            assertThat(result.status()).isEqualTo(404);
            assertThat(result.text("/message")).isEqualTo(get("/api/v1/appointments/" + ANY, stranger).text("/message"));
        }
        assertThat(post("/api/v1/appointments/" + id + "/cancel", token("PATIENT", UUID.randomUUID()), Map.of("reason", "Phá")).status()).isEqualTo(404);
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/v1/appointments/available-slots?doctorId=" + ANY + "&date=2020-01-01,PATIENT,400",
            "GET,/api/v1/appointments/available-slots?doctorId=" + ANY + "&date=2020-01-01,SERVICE,403",
            "POST,/api/v1/appointments,DOCTOR,403", "POST,/api/v1/appointments,ADMIN,403", "POST,/api/v1/appointments,,401",
            "GET,/api/v1/appointments,ADMIN,403", "GET,/api/v1/appointments,,401", "GET,/api/v1/appointments/" + ANY + ",ADMIN,403",
            "POST,/api/v1/appointments/" + ANY + "/confirm,PATIENT,403", "POST,/api/v1/appointments/" + ANY + "/confirm,DOCTOR,403",
            "POST,/api/v1/appointments/" + ANY + "/confirm,RECEPTIONIST,404",
            "POST,/api/v1/appointments/" + ANY + "/reschedule,DOCTOR,403", "POST,/api/v1/appointments/" + ANY + "/cancel,DOCTOR,403",
            "POST,/api/v1/appointments/" + ANY + "/cancel,ADMIN,403", "POST,/api/v1/appointments/" + ANY + "/no-show,PATIENT,403"})
    void maTranQuyen(String method, String path, String role, int expected) {
        String token = role == null ? null : token(role, UUID.randomUUID());
        Object body = "GET".equals(method) ? null : Map.of("doctorId", ANY, "startAt", at("01:00"), "reason", "x");
        assertThat(call(HttpMethod.valueOf(method), path, token, body, "Idempotency-Key", "khoa-ma-tran").status()).isEqualTo(expected);
    }

    private java.util.List<String> freeSlots(String token) {
        return get("/api/v1/appointments/available-slots?doctorId=" + doctorId + "&date=" + DAY, token)
                .body().at("/data").valueStream().map(s -> s.at("/startAt").asString()).toList();
    }

    private Result startExamination(String id, UUID asDoctor) {
        return post("/internal/appointments/" + id + "/start-examination?doctorId=" + asDoctor, token("SERVICE", UUID.randomUUID()), null);
    }

    private String status(String id, String token) {
        return get("/api/v1/appointments/" + id, token).text("/data/appointment/status");
    }

    /** Mượn outbox của chính service này để gửi event giống hệt event của doctor-service. */
    private void shiftCancelled(String from, String to, Instant cancelledAt) {
        var payload = Map.of("doctorId", doctorId, "startAt", at(from), "endAt", at(to), "cancelledAt", cancelledAt);
        tx.executeWithoutResult(s -> outbox.append("doctor.shift-cancelled", doctorId, payload));
    }

    /** Không chờ được tới giờ khám thật nên dời giờ hẹn trong database. */
    private void moveStart(String id, Instant startAt) {
        jdbc.sql("update appointments set start_at = ?, end_at = ? where id = ?")
                .params(java.sql.Timestamp.from(startAt), java.sql.Timestamp.from(startAt.plusSeconds(1800)), UUID.fromString(id)).update();
    }
}
