package com.hospital.billing.service;

import com.hospital.billing.entity.InvoiceItem;
import com.hospital.billing.entity.ServicePrice;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** BR-11: tiền tính từ bảng giá, không nhận con số nào từ bên ngoài ngoài mã dịch vụ và số lượng. */
public final class InvoiceCalculator {
    public static final String CONSULTATION = "CONSULTATION";

    public record Used(String code, int quantity) {}

    private InvoiceCalculator() {}

    /** Luôn có đúng một dòng tiền khám, kể cả khi bác sĩ không ghi dịch vụ nào hoặc lỡ ghi cả tiền khám vào. */
    public static List<InvoiceItem> lines(List<Used> used, Map<String, ServicePrice> prices) {
        return Stream.concat(Stream.of(new Used(CONSULTATION, 1)), used.stream().filter(u -> !CONSULTATION.equals(u.code())))
                .map(u -> InvoiceItem.of(priceOf(u.code(), prices), u.quantity())).toList();
    }

    /** Mã không có trong bảng giá thì dừng, event vào dead-letter: lập hóa đơn thiếu một dòng là thu sai tiền mà không ai biết. */
    private static ServicePrice priceOf(String code, Map<String, ServicePrice> prices) {
        var price = prices.get(code);
        if (price == null) throw new IllegalStateException("No price for service " + code);
        return price;
    }
}
