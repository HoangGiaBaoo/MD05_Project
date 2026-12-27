package com.hospital.billing;

import com.hospital.billing.entity.Invoice;
import com.hospital.billing.entity.InvoiceItem;
import com.hospital.billing.entity.ServicePrice;
import com.hospital.billing.service.InvoiceCalculator;
import com.hospital.billing.service.InvoiceCalculator.Used;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvoiceCalculatorTest {
    final ServicePrice bloodTest = price("BLOOD_TEST", "80000");
    final Map<String, ServicePrice> prices = Map.of("CONSULTATION", price("CONSULTATION", "150000"), "BLOOD_TEST", bloodTest);

    /** Tính tay: 150.000 + 2 × 80.000 = 310.000. */
    @Test
    void khamVaHaiLanXetNghiemMau() {
        var lines = InvoiceCalculator.lines(List.of(new Used("BLOOD_TEST", 2)), prices);
        assertThat(lines).extracting(InvoiceItem::code).containsExactly("CONSULTATION", "BLOOD_TEST");
        assertThat(lines).extracting(InvoiceItem::amount).containsExactly(new BigDecimal("150000"), new BigDecimal("160000"));
        assertThat(total(lines)).isEqualByComparingTo("310000");
    }

    @Test
    void khongDungDichVuNaoVanCoTienKham() {
        assertThat(total(InvoiceCalculator.lines(List.of(), prices))).isEqualByComparingTo("150000");
    }

    @Test
    void bacSiLoGhiCaTienKhamThiCungChiTinhMotLan() {
        var lines = InvoiceCalculator.lines(List.of(new Used("CONSULTATION", 3)), prices);
        assertThat(lines).hasSize(1);
        assertThat(total(lines)).isEqualByComparingTo("150000");
    }

    /** BR-10. */
    @Test
    void doiBangGiaKhongDoiHoaDonDaLap() {
        var lines = InvoiceCalculator.lines(List.of(new Used("BLOOD_TEST", 1)), prices);
        bloodTest.update("Xét nghiệm máu mới", new BigDecimal("999000"));
        assertThat(total(lines)).isEqualByComparingTo("230000");
        assertThat(lines.getLast().name()).isEqualTo("BLOOD_TEST");
    }

    @Test
    void maKhongCoTrongBangGiaThiDungChuKhongLapHoaDonThieu() {
        assertThatThrownBy(() -> InvoiceCalculator.lines(List.of(new Used("MRI", 1)), prices)).hasMessageContaining("MRI");
    }

    private static BigDecimal total(List<InvoiceItem> lines) {
        return new Invoice(UUID.randomUUID(), UUID.randomUUID(), "Bệnh nhân", Instant.EPOCH, lines, Instant.EPOCH).getTotalAmount();
    }

    private static ServicePrice price(String code, String amount) {
        return new ServicePrice(code, code, new BigDecimal(amount));
    }
}
