package com.hospital.notification.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {
    @Id
    private UUID id;
    private UUID eventId;
    private UUID recipientId;
    private String eventType;
    private String message;
    private Instant createdAt;
    private Instant readAt;

    public Notification(UUID eventId, String eventType, UUID recipientId, String message, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.eventId = eventId;
        this.eventType = eventType;
        this.recipientId = recipientId;
        this.message = message;
        this.createdAt = createdAt;
    }

    /** Đọc lại lần nữa thì giữ nguyên giờ đọc đầu tiên. */
    public void markRead(Instant now) {
        if (readAt == null) readAt = now;
    }
}
