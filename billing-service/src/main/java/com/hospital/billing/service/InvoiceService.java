package com.hospital.billing.service;

import com.hospital.billing.dto.InvoiceDetailResponse;
import com.hospital.billing.dto.InvoiceResponse;
import com.hospital.billing.entity.Invoice;
import com.hospital.billing.entity.InvoiceStatus;
import com.hospital.billing.entity.Payment;
import com.hospital.billing.entity.ServicePrice;
import com.hospital.billing.repository.InvoiceRepository;
import com.hospital.billing.repository.PaymentRepository;
import com.hospital.billing.repository.ServicePriceRepository;
import com.hospital.common.api.PageResponse;
import com.hospital.common.idempotency.IdempotencyService;
import com.hospital.common.messaging.OutboxService;
import com.hospital.common.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {
    private static final String PAY = "invoice.pay";

    /** Mọi thứ cần để lập hóa đơn, gom đủ trước khi mở transaction. */
    public record Examined(UUID examinationId, UUID patientId, String patientName, Instant appointmentAt, List<InvoiceCalculator.Used> used) {}

    record InvoiceChanged(UUID invoiceId, UUID patientId, BigDecimal totalAmount) {}

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final ServicePriceRepository prices;
    private final IdempotencyService idempotency;
    private final OutboxService outbox;
    private final Clock clock;

    /** BR-09. Cùng một event giao lại thì processed_events đã chặn; ở đây chặn nốt hai event khác nhau của cùng một lần khám. */
    @Transactional
    public void createFor(Examined e) {
        if (invoices.existsByExaminationId(e.examinationId())) return;
        var priceList = prices.findAll().stream().collect(Collectors.toMap(ServicePrice::getCode, Function.identity()));
        var invoice = invoices.save(new Invoice(e.examinationId(), e.patientId(), e.patientName(), e.appointmentAt(),
                InvoiceCalculator.lines(e.used(), priceList), clock.instant()));
        publish("invoice.created", invoice);
    }

    @Transactional(readOnly = true)
    public InvoiceDetailResponse get(CurrentUser caller, UUID id) {
        return InvoiceDetailResponse.of(InvoiceAccess.require(invoices.findById(id), caller));
    }

    /** Bệnh nhân bị lọc ngay trong câu truy vấn; lễ tân và quản trị xem tất cả. */
    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> search(CurrentUser caller, InvoiceStatus status, int page, int size) {
        var statuses = status == null ? List.of(InvoiceStatus.values()) : List.of(status);
        var newestFirst = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")));
        return PageResponse.of(caller.is("PATIENT") ? invoices.findByPatientIdAndStatusIn(caller.id(), statuses, newestFirst)
                : invoices.findByStatusIn(statuses, newestFirst), InvoiceResponse::of);
    }

    /**
     * Khóa hóa đơn trước rồi mới xem khóa chống gửi lặp. Gửi lại vì rớt mạng thì nhận kết quả cũ; người khác đã trả rồi thì báo
     * đã thanh toán. Cả hai trường hợp đều không ghi thêm lần thu tiền nào.
     */
    @Transactional
    public InvoiceDetailResponse pay(CurrentUser caller, UUID id, String idempotencyKey) {
        var invoice = InvoiceAccess.require(invoices.findByIdForUpdate(id), caller);
        if (idempotency.claim(caller.id(), PAY, idempotencyKey, id.toString()).isEmpty()) {
            invoice.pay();
            payments.save(new Payment(invoice, caller.id(), clock.instant()));
            idempotency.complete(caller.id(), PAY, idempotencyKey, id);
            publish("invoice.paid", invoice);
        }
        return InvoiceDetailResponse.of(invoice);
    }

    @Transactional
    public InvoiceDetailResponse voidInvoice(CurrentUser caller, UUID id, String reason) {
        var invoice = InvoiceAccess.require(invoices.findByIdForUpdate(id), caller);
        invoice.voidWith(reason);
        log.info("Invoice voided invoiceId={} by={}", id, caller.id());
        return InvoiceDetailResponse.of(invoice);
    }

    private void publish(String eventType, Invoice invoice) {
        outbox.append(eventType, invoice.getId(), new InvoiceChanged(invoice.getId(), invoice.getPatientId(), invoice.getTotalAmount()));
        log.info("Invoice changed invoiceId={} status={}", invoice.getId(), invoice.getStatus());
    }
}
