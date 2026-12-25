package com.hospital.common.messaging;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class OutboxEvent {
    @Id
    private UUID id;
    private String eventType;       // appointment.booked; phần trước dấu chấm quyết định topic
    private String aggregateId;
    private String correlationId;
    private String payload;         // JSON, cột text
    private Instant occurredAt;
    private Instant publishedAt;    // null = chưa gửi

    void markPublished(Instant now) {
        this.publishedAt = now;
    }
}
