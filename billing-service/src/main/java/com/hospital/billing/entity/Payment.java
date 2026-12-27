package com.hospital.billing.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Thanh toán mô phỏng: không gọi cổng thanh toán nào, chỉ ghi lại ai trả, bao nhiêu, lúc nào. */
@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment implements Persistable<UUID> {
    @Id
    private UUID id;
    private UUID invoiceId;
    private BigDecimal amount;
    private UUID paidBy;
    private Instant paidAt;

    public Payment(Invoice invoice, UUID paidBy, Instant now) {
        this.id = UUID.randomUUID();
        this.invoiceId = invoice.getId();
        this.amount = invoice.getTotalAmount();
        this.paidBy = paidBy;
        this.paidAt = now;
    }

    @Override
    public boolean isNew() {
        return true;             // chỉ thêm, không bao giờ sửa: khỏi phải đọc database trước mỗi lần ghi
    }
}
