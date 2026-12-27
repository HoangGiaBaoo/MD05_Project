package com.hospital.billing;

import com.hospital.test.FakeService;
import com.hospital.test.ServiceIT;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Nền chung: appointment-service giả, và cách phát event examination.completed giống hệt examination-service. */
abstract class BillingIT extends ServiceIT {
    static final FakeService APPOINTMENTS = new FakeService();

    final UUID patientId = UUID.randomUUID();

    @DynamicPropertySource
    static void others(DynamicPropertyRegistry registry) {
        registry.add("APPOINTMENT_SERVICE_URL", APPOINTMENTS::url);
    }

    @BeforeEach
    void othersUp() {
        APPOINTMENTS.down(false);
    }

    /** Trả về id của lần khám. */
    @SafeVarargs
    final UUID examined(Map<String, Object>... items) {
        UUID examinationId = UUID.randomUUID();
        examined(examinationId, items);
        return examinationId;
    }

    @SafeVarargs
    final void examined(UUID examinationId, Map<String, Object>... items) {
        UUID appointmentId = UUID.randomUUID();
        APPOINTMENTS.answer("/internal/appointments/" + appointmentId, json.writeValueAsString(Map.of("id", appointmentId,
                "patientId", patientId, "patientName", "Bệnh nhân Giả", "startAt", "2027-01-11T02:00:00Z", "status", "CONFIRMED")));
        publish("examination.completed", examinationId, Map.of("examinationId", examinationId, "appointmentId", appointmentId,
                "patientId", patientId, "doctorId", UUID.randomUUID(), "items", List.of(items)));
    }

    String invoiceOf(UUID examinationId) {
        Awaitility.await().atMost(Duration.ofSeconds(40)).until(() -> invoices(examinationId) == 1);
        return jdbc.sql("select id from invoices where examination_id = ?").param(examinationId).query(UUID.class).single().toString();
    }

    long invoices(UUID examinationId) {
        return count("select count(*) from invoices where examination_id = ?", examinationId);
    }

    long events(String type, String invoiceId) {
        return count("select count(*) from outbox_events where event_type = ? and aggregate_id = ?", type, invoiceId);
    }
}
