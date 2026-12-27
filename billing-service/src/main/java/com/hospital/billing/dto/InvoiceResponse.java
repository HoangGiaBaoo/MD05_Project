package com.hospital.billing.dto;

import com.hospital.billing.entity.Invoice;
import com.hospital.billing.entity.InvoiceStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record InvoiceResponse(UUID id, String patientName, Instant appointmentAt, BigDecimal totalAmount, InvoiceStatus status, Instant createdAt) {
    public static InvoiceResponse of(Invoice i) {
        return new InvoiceResponse(i.getId(), i.getPatientName(), i.getAppointmentAt(), i.getTotalAmount(), i.getStatus(), i.getCreatedAt());
    }
}
