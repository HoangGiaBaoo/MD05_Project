package com.hospital.billing.entity;

import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

/** BR-10: tên và đơn giá chép từ bảng giá lúc lập hóa đơn. Bảng giá đổi sau đó không đụng tới dòng này. */
@Embeddable
public record InvoiceItem(String code, String name, BigDecimal unitPrice, int quantity, BigDecimal amount) {
    public static InvoiceItem of(ServicePrice price, int quantity) {
        return new InvoiceItem(price.getCode(), price.getName(), price.getUnitPrice(), quantity,
                price.getUnitPrice().multiply(BigDecimal.valueOf(quantity)));
    }
}
