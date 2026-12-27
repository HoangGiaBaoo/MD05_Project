package com.hospital.billing;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** BR-09: Kafka giao ít nhất một lần, còn tiền thì chỉ được tính một lần. */
class DuplicateEventIT extends BillingIT {
    @Test
    void giaoLaiCungMotEventChiCoMotHoaDon() {
        UUID examinationId = examined(Map.of("code", "BLOOD_TEST", "quantity", 2));
        String invoiceId = invoiceOf(examinationId);

        redeliver("examination.completed", examinationId);
        waitForNextEvent();
        assertThat(invoices(examinationId)).isEqualTo(1);
        assertThat(events("invoice.created", invoiceId)).as("cũng chỉ báo một lần").isEqualTo(1);
    }

    /** Hai event khác nhau (eventId khác) cho cùng một lần khám: processed_events không nhận ra, phải nhờ tới examination_id. */
    @Test
    void haiEventKhacNhauCuaCungLanKhamChiCoMotHoaDon() {
        UUID examinationId = examined();
        String invoiceId = invoiceOf(examinationId);

        examined(examinationId, Map.of("code", "XRAY", "quantity", 1));
        waitForNextEvent();
        assertThat(invoices(examinationId)).isEqualTo(1);
        assertThat(jdbc.sql("select total_amount from invoices where id = ?").param(UUID.fromString(invoiceId))
                .query(java.math.BigDecimal.class).single())
                .isEqualByComparingTo("150000");
        assertThat(count("select count(*) from outbox_events where event_type = 'invoice.created' and aggregate_id = ?", invoiceId)).isEqualTo(1);
    }

    /** appointment-service chết đúng lúc event tới: hóa đơn chờ, không mất. */
    @Test
    void serviceKiaChetThiHoaDonToiMuonChuKhongMat() {
        APPOINTMENTS.down(true);
        UUID examinationId = examined();
        Awaitility.await().atMost(Duration.ofSeconds(20)).until(() -> APPOINTMENTS.callsWhileDown() > 0);
        assertThat(invoices(examinationId)).isZero();
        APPOINTMENTS.down(false);
        invoiceOf(examinationId);
    }

    /** Chờ chắc chắn event vừa phát đã được đọc: mọi event đã gửi đi, và consumer không còn tụt lại sau. */
    private void waitForNextEvent() {
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> count("select count(*) from outbox_events where published_at is null") == 0);
        awaitConsumed("billing-service", "examination.events");
    }
}
