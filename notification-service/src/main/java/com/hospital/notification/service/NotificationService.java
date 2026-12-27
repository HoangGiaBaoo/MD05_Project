package com.hospital.notification.service;

import com.hospital.common.api.PageResponse;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.notification.dto.NotificationResponse;
import com.hospital.notification.entity.Notification;
import com.hospital.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository notifications;
    private final MessageWriter messages;
    private final Clock clock;

    /**
     * "Gửi" là lưu lại để người nhận thấy trên web, kèm một dòng log chỉ có ID. occurredAt là lúc event được phát: service này chết
     * vài giờ rồi sống lại thì thông báo vẫn mang đúng giờ sự việc xảy ra.
     */
    @Transactional
    public void send(UUID eventId, String eventType, String body, Instant occurredAt) {
        for (var message : messages.write(eventType, body)) {
            var saved = notifications.save(new Notification(eventId, eventType, message.recipientId(), message.text(), occurredAt));
            log.info("Notification sent notificationId={} type={} recipientId={}", saved.getId(), eventType, message.recipientId());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> mine(UUID me, boolean unreadOnly, int page, int size) {
        var newestFirst = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")));
        return PageResponse.of(unreadOnly ? notifications.findByRecipientIdAndReadAtIsNull(me, newestFirst)
                : notifications.findByRecipientId(me, newestFirst), NotificationResponse::of);
    }

    /** Của người khác thì trả lời y như không tồn tại. */
    @Transactional
    public NotificationResponse markRead(UUID me, UUID id) {
        var notification = notifications.findByIdAndRecipientId(id, me)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy thông báo"));
        notification.markRead(clock.instant());
        return NotificationResponse.of(notification);
    }
}
