package com.hospital.notification;

import com.hospital.test.ServiceIT;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class NotificationApiIT extends ServiceIT {
    final UUID patientId = UUID.randomUUID();
    final UUID doctorId = UUID.randomUUID();
    final String patient = "PATIENT";

    @Test
    void datLichThiBaoChoCaHaiBenRoiDanhDauDaDoc(CapturedOutput log) {
        booked(UUID.randomUUID());
        String mine = token(patient, patientId);
        awaitTotal(mine, 1);
        awaitTotal(token("DOCTOR", doctorId), 1);

        var first = get("/api/v1/notifications", mine);
        assertThat(first.text("/data/items/0/message")).contains("09:00 ngày 11/01/2027");
        assertThat(first.body().at("/data/items/0/read").asBoolean()).isFalse();
        String path = "/api/v1/notifications/" + first.text("/data/items/0/id") + "/read";
        assertThat(post(path, mine, null).body().at("/data/read").asBoolean()).isTrue();
        assertThat(post(path, mine, null).status()).as("bấm hai lần").isEqualTo(200);
        assertThat(total("/api/v1/notifications?unread=true", mine)).isZero();
        assertThat(total("/api/v1/notifications", mine)).isEqualTo(1);

        assertThat(log.getAll()).contains("Notification sent").doesNotContain("09:00 ngày");
    }

    /** Kafka giao lại thì không báo hai lần. */
    @Test
    void giaoLaiCungEventChiBaoMotLan() {
        UUID appointmentId = UUID.randomUUID();
        booked(appointmentId);
        awaitTotal(token(patient, patientId), 1);

        redeliver("appointment.booked", appointmentId);
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> count("select count(*) from outbox_events where published_at is null") == 0);
        awaitConsumed("notification-service", "appointment.events");
        assertThat(total("/api/v1/notifications", token(patient, patientId))).isEqualTo(1);
    }

    /** Ba topic khác nhau đều tới được; kết quả khám chỉ báo là đã có. */
    @Test
    void khamXongVaHoaDonThiChiBaoBenhNhan() {
        UUID id = UUID.randomUUID();
        publish("examination.completed", id, Map.of("examinationId", id, "patientId", patientId, "doctorId", doctorId));
        publish("invoice.created", id, Map.of("invoiceId", id, "patientId", patientId, "totalAmount", 310000));
        publish("invoice.paid", id, Map.of("invoiceId", id, "patientId", patientId, "totalAmount", 310000));
        awaitTotal(token(patient, patientId), 3);
        assertThat(get("/api/v1/notifications", token(patient, patientId)).raw())
                .contains("Đã có kết quả khám, đăng nhập để xem", "Có hóa đơn mới: 310.000 đồng", "đã được thanh toán");
        assertThat(total("/api/v1/notifications", token("DOCTOR", doctorId))).isZero();
    }

    @Test
    void thongBaoCuaNguoiKhacThiNhuKhongTonTai() {
        booked(UUID.randomUUID());
        awaitTotal(token(patient, patientId), 1);
        String id = get("/api/v1/notifications", token(patient, patientId)).text("/data/items/0/id");

        String stranger = token(patient, UUID.randomUUID());
        assertThat(total("/api/v1/notifications", stranger)).isZero();
        for (String who : new String[]{stranger, token("ADMIN", UUID.randomUUID()), token("DOCTOR", doctorId)}) {
            var result = post("/api/v1/notifications/" + id + "/read", who, null);
            assertThat(result.status()).isEqualTo(404);
            assertThat(result.text("/message")).isEqualTo(post("/api/v1/notifications/" + ANY + "/read", who, null).text("/message"));
        }
        assertThat(total("/api/v1/notifications?unread=true", token(patient, patientId))).as("vẫn chưa đọc").isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"GET,,401", "GET,/" + ANY + "/read,401", "POST,/" + ANY + "/read,401"})
    void khongTokenThiBiChan(String method, String path, int expected) {
        assertThat(call(HttpMethod.valueOf(method), "/api/v1/notifications" + (path == null ? "" : path), null, null).status()).isEqualTo(expected);
        assertThat(get("/api/v1/notifications", token("SERVICE", UUID.randomUUID())).status()).isEqualTo(403);
    }

    private void booked(UUID appointmentId) {
        publish("appointment.booked", appointmentId, Map.of("appointmentId", appointmentId, "patientId", patientId, "doctorId", doctorId,
                "startAt", "2027-01-11T02:00:00Z"));
    }

    private void awaitTotal(String token, int expected) {
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> total("/api/v1/notifications", token) == expected);
    }

    private int total(String path, String token) {
        return get(path, token).body().at("/data/totalItems").asInt();
    }
}
