package com.hospital.billing.entity;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Số tiền chốt lúc lập, không có method nào sửa được. Trạng thái chỉ đổi qua pay() và voidWith(). */
@Entity
@Table(name = "invoices")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Invoice {
    @Id
    private UUID id;
    private UUID examinationId;
    private UUID patientId;
    private String patientName;
    private Instant appointmentAt;
    private BigDecimal totalAmount;
    @Enumerated(EnumType.STRING)
    private InvoiceStatus status;
    private String voidReason;
    private Instant createdAt;
    @Version
    private Long version;
    @ElementCollection
    @CollectionTable(name = "invoice_items", joinColumns = @JoinColumn(name = "invoice_id"))
    private List<InvoiceItem> items;

    /** items là kết quả của InvoiceCalculator; tổng tiền cộng từ chính các dòng đó nên không thể lệch nhau. */
    public Invoice(UUID examinationId, UUID patientId, String patientName, Instant appointmentAt, List<InvoiceItem> items, Instant now) {
        this.id = UUID.randomUUID();
        this.examinationId = examinationId;
        this.patientId = patientId;
        this.patientName = patientName;
        this.appointmentAt = appointmentAt;
        this.items = items;
        this.totalAmount = items.stream().map(InvoiceItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        this.status = InvoiceStatus.UNPAID;
        this.createdAt = now;
    }

    public void pay() {
        moveTo(InvoiceStatus.PAID);
    }

    public void voidWith(String reason) {
        moveTo(InvoiceStatus.VOID);
        voidReason = reason;
    }

    private void moveTo(InvoiceStatus to) {
        if (!status.canMoveTo(to)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, status == InvoiceStatus.PAID
                    ? "Hóa đơn này đã được thanh toán" : "Hóa đơn này đã bị hủy");
        }
        status = to;
    }
}
