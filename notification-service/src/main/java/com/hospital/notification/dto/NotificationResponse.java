package com.hospital.notification.dto;

import com.hospital.notification.entity.Notification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, String eventType, String message, Instant createdAt, boolean read) {
    public static NotificationResponse of(Notification n) {
        return new NotificationResponse(n.getId(), n.getEventType(), n.getMessage(), n.getCreatedAt(), n.getReadAt() != null);
    }
}
