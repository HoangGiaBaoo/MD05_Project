package com.hospital.billing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class BillingApiIT extends BillingIT {
    @Test
    void khamXongCoHoaDonRoiThanhToan(CapturedOutput log) {
        String mine = token("PATIENT", patientId);
        String id = invoiceOf(examined(Map.of("code", "BLOOD_TEST", "quantity", 2)));

        var unpaid = get("/api/v1/invoices/" + id, mine);
        assertThat(unpaid.text("/data/invoice/status")).isEqualTo("UNPAID");
        assertThat(unpaid.body().at("/data/invoice/totalAmount").decimalValue()).as("150.000 + 2 × 80.000").isEqualByComparingTo("310000");
        assertThat(unpaid.body().at("/data/items").valueStream().map(i -> i.at("/code").asString()))
                .containsExactly("CONSULTATION", "BLOOD_TEST");

        assertThat(pay(id, mine, "khoa-tra-tien").text("/data/invoice/status")).isEqualTo("PAID");
        assertThat(pay(id, mine, "khoa-tra-tien").status()).as("gửi lại vì rớt mạng thì nhận kết quả cũ").isEqualTo(200);
        assertThat(pay(id, mine, "khoa-khac-hoan-toan").code()).isEqualTo("INVALID_STATE");
        assertThat(payments(id)).isEqualTo(1);
        assertThat(events("invoice.paid", id)).isEqualTo(1);

        String event = jdbc.sql("select payload from outbox_events where event_type = 'invoice.paid' and aggregate_id = ?")
                .param(id).query(String.class).single();
        assertThat(json.readTree(event).propertyNames()).containsExactlyInAnyOrder("invoiceId", "patientId", "totalAmount");
        assertThat(log.getAll()).doesNotContain("Bệnh nhân Giả");
    }

    /** Bệnh nhân bấm trả trên web đúng lúc lễ tân thu tiền tại quầy, mỗi bên lại bấm nhiều lần. */
    @Test
    void nhieuNguoiCungTraMotHoaDonThiChiThuTienMotLan() throws Exception {
        String id = invoiceOf(examined());
        String mine = token("PATIENT", patientId);
        String desk = token("RECEPTIONIST", UUID.randomUUID());
        var go = new CountDownLatch(1);
        List<Future<Result>> byPatient = new ArrayList<>();
        List<Future<Result>> byDesk = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 5; i++) {
                byPatient.add(pool.submit(() -> { go.await(); return pay(id, mine, "khoa-cua-benh-nhan"); }));
                byDesk.add(pool.submit(() -> { go.await(); return pay(id, desk, "khoa-cua-le-tan"); }));
            }
            go.countDown();
        }
        var patientOk = succeeded(byPatient);
        var deskOk = succeeded(byDesk);
        assertThat(List.of(patientOk, deskOk)).as("bên trả trước được cả 5 lần, bên kia không lần nào").containsExactlyInAnyOrder(5L, 0L);
        assertThat(payments(id)).isEqualTo(1);
        assertThat(events("invoice.paid", id)).isEqualTo(1);
    }

    @Test
    void khoaDaDungChoHoaDonKhacThiTuChoi() {
        String mine = token("PATIENT", patientId);
        String first = invoiceOf(examined());
        String second = invoiceOf(examined());
        pay(first, mine, "mot-khoa-dung-lai");
        assertThat(pay(second, mine, "mot-khoa-dung-lai").code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(payments(second)).isZero();
        assertThat(post("/api/v1/invoices/" + second + "/pay", mine, null).status()).as("thiếu Idempotency-Key").isEqualTo(400);
    }

    @Test
    void quanTriHuyThiKhongTraDuocNua() {
        String admin = token("ADMIN", UUID.randomUUID());
        String mine = token("PATIENT", patientId);
        String id = invoiceOf(examined());
        assertThat(post("/api/v1/invoices/" + id + "/void", admin, Map.of("reason", " ")).status()).isEqualTo(400);
        assertThat(post("/api/v1/invoices/" + id + "/void", admin, Map.of("reason", " Lập nhầm ")).text("/data/voidReason")).isEqualTo("Lập nhầm");
        assertThat(pay(id, mine, "khoa-tra-tien").code()).isEqualTo("INVALID_STATE");

        String paid = invoiceOf(examined());
        pay(paid, mine, "khoa-tra-tien-2");
        assertThat(post("/api/v1/invoices/" + paid + "/void", admin, Map.of("reason", "Muộn rồi")).code()).isEqualTo("INVALID_STATE");
    }

    /** BR-10, BR-11. Bảng giá dùng chung cho cả lớp test nên thêm mã riêng, không đụng giá của ba mã có sẵn. */
    @Test
    void doiGiaChiApDungChoHoaDonLapSau() {
        String admin = token("ADMIN", UUID.randomUUID());
        assertThat(post("/api/v1/service-prices", admin, price("ULTRASOUND", 200000)).status()).isEqualTo(201);
        assertThat(post("/api/v1/service-prices", admin, price("ULTRASOUND", 1)).code()).isEqualTo("DUPLICATE_RESOURCE");
        String before = invoiceOf(examined(Map.of("code", "ULTRASOUND", "quantity", 1)));

        var changed = call(HttpMethod.PUT, "/api/v1/service-prices/ULTRASOUND", admin, Map.of("name", "Siêu âm màu", "unitPrice", 250000));
        assertThat(changed.status()).isEqualTo(200);
        String after = invoiceOf(examined(Map.of("code", "ULTRASOUND", "quantity", 1)));
        assertThat(total(before)).isEqualByComparingTo("350000");
        assertThat(total(after)).isEqualByComparingTo("400000");

        assertThat(call(HttpMethod.PUT, "/api/v1/service-prices/KHONG_CO", admin, Map.of("name", "x", "unitPrice", 1)).status()).isEqualTo(404);
        for (Object bad : new Object[]{0, -5, 1.5, 1_000_000_000}) {
            assertThat(call(HttpMethod.PUT, "/api/v1/service-prices/XRAY", admin, Map.of("name", "x", "unitPrice", bad)).status())
                    .as("" + bad).isEqualTo(400);
        }
        assertThat(get("/api/v1/service-prices", token("DOCTOR", UUID.randomUUID())).raw()).contains("CONSULTATION", "BLOOD_TEST", "XRAY");
    }

    @Test
    void moiNguoiChiThayHoaDonCuaMinh() {
        String id = invoiceOf(examined());
        String mine = token("PATIENT", patientId);
        assertThat(get("/api/v1/invoices", mine).body().at("/data/totalItems").asInt()).isEqualTo(1);
        assertThat(get("/api/v1/invoices?status=PAID", mine).body().at("/data/totalItems").asInt()).isZero();
        assertThat(get("/api/v1/invoices?status=UNPAID&size=100", token("RECEPTIONIST", UUID.randomUUID())).raw()).contains(id, "Bệnh nhân Giả");

        String stranger = token("PATIENT", UUID.randomUUID());
        assertThat(get("/api/v1/invoices", stranger).body().at("/data/totalItems").asInt()).isZero();
        assertThat(get("/api/v1/invoices/" + id, stranger).status()).isEqualTo(404);
        assertThat(get("/api/v1/invoices/" + id, stranger).text("/message")).isEqualTo(get("/api/v1/invoices/" + ANY, stranger).text("/message"));
        assertThat(pay(id, stranger, "khoa-nguoi-la").status()).isEqualTo(404);
        assertThat(payments(id)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"GET,/service-prices,,401", "GET,/service-prices,SERVICE,403",
            "POST,/service-prices,RECEPTIONIST,403", "POST,/service-prices,DOCTOR,403",
            "PUT,/service-prices/XRAY,PATIENT,403", "PUT,/service-prices/XRAY,,401", "GET,/invoices,,401", "GET,/invoices,DOCTOR,403",
            "GET,/invoices/" + ANY + ",DOCTOR,403", "GET,/invoices/" + ANY + ",ADMIN,404", "POST,/invoices/" + ANY + "/pay,,401",
            "POST,/invoices/" + ANY + "/pay,ADMIN,403", "POST,/invoices/" + ANY + "/pay,DOCTOR,403",
            "POST,/invoices/" + ANY + "/pay,RECEPTIONIST,404",
            "POST,/invoices/" + ANY + "/void,PATIENT,403", "POST,/invoices/" + ANY + "/void,RECEPTIONIST,403",
            "POST,/invoices/" + ANY + "/void,ADMIN,404"})
    void maTranQuyen(String method, String path, String role, int expected) {
        String token = role == null ? null : token(role, UUID.randomUUID());
        Object body = "GET".equals(method) ? null : Map.of("code", "KHAC", "name", "x", "unitPrice", 1, "reason", "x");
        assertThat(call(HttpMethod.valueOf(method), "/api/v1" + path, token, body, "Idempotency-Key", "khoa-ma-tran").status()).isEqualTo(expected);
    }

    private Result pay(String invoiceId, String token, String key) {
        return post("/api/v1/invoices/" + invoiceId + "/pay", token, null, "Idempotency-Key", key);
    }

    private long payments(String invoiceId) {
        return count("select count(*) from payments where invoice_id = ?", UUID.fromString(invoiceId));
    }

    private java.math.BigDecimal total(String invoiceId) {
        return get("/api/v1/invoices/" + invoiceId, token("ADMIN", UUID.randomUUID())).body().at("/data/invoice/totalAmount").decimalValue();
    }

    private static long succeeded(List<Future<Result>> results) throws Exception {
        long ok = 0;
        for (var result : results) {
            if (result.get().status() == 200) ok++;
            else assertThat(result.get().code()).isEqualTo("INVALID_STATE");
        }
        return ok;
    }

    private static Map<String, Object> price(String code, int amount) {
        return Map.of("code", code, "name", "Siêu âm", "unitPrice", amount);
    }
}
