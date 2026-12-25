package com.hospital.common.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ProcessedEvents {
    private final JdbcClient jdbc;

    /** true nếu lần đầu gặp event. Cùng transaction với xử lý: xử lý lỗi thì dấu này cũng rollback. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(UUID eventId) {
        return jdbc.sql("insert into processed_events(event_id) values (:id) on conflict do nothing")
                .param("id", eventId).update() == 1;
    }
}
