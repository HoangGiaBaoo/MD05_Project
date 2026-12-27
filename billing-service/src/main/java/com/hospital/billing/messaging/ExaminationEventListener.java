package com.hospital.billing.messaging;

import com.hospital.billing.client.AppointmentClient;
import com.hospital.billing.service.InvoiceCalculator;
import com.hospital.billing.service.InvoiceService;
import com.hospital.common.messaging.EventConsumer;
import com.hospital.common.messaging.EventTopics;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class ExaminationEventListener {
    record ExaminationCompleted(UUID examinationId, UUID appointmentId, UUID patientId, List<InvoiceCalculator.Used> items) {}

    private final EventConsumer events;
    private final AppointmentClient appointments;
    private final InvoiceService invoices;
    private final JsonMapper json;

    @KafkaListener(topics = EventTopics.EXAMINATION)
    void on(ConsumerRecord<String, String> message) {
        events.askThenHandleOnce(message, this::examined, invoices::createFor);
    }

    /** Hỏi họ tên trước khi mở transaction vì event không được chứa họ tên. appointment-service đang chết thì chờ, không bỏ hóa đơn. */
    private InvoiceService.Examined examined(String type, String body) {
        if (!"examination.completed".equals(type)) return null;
        var e = json.readValue(body, ExaminationCompleted.class);
        var appointment = appointments.find(e.appointmentId()).orElseThrow();
        return new InvoiceService.Examined(e.examinationId(), e.patientId(), appointment.patientName(), appointment.startAt(), e.items());
    }
}
