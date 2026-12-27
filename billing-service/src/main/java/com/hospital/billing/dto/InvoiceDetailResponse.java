package com.hospital.billing.dto;

import com.hospital.billing.entity.Invoice;
import com.hospital.billing.entity.InvoiceItem;
import com.hospital.billing.service.InvoiceCalculator;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

public record InvoiceDetailResponse(InvoiceResponse invoice, String voidReason, List<Item> items) {
    public record Item(String code, String name, BigDecimal unitPrice, int quantity, BigDecimal amount) {}

    /** Database không giữ thứ tự dòng: xếp lại để lần nào mở hóa đơn cũng thấy như nhau. */
    private static final Comparator<InvoiceItem> CONSULTATION_FIRST =
            Comparator.comparing((InvoiceItem line) -> !InvoiceCalculator.CONSULTATION.equals(line.code())).thenComparing(InvoiceItem::name);

    public static InvoiceDetailResponse of(Invoice i) {
        var lines = i.getItems().stream().sorted(CONSULTATION_FIRST)
                .map(line -> new Item(line.code(), line.name(), line.unitPrice(), line.quantity(), line.amount())).toList();
        return new InvoiceDetailResponse(InvoiceResponse.of(i), i.getVoidReason(), lines);
    }
}
