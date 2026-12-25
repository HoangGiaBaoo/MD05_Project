package com.hospital.common.messaging;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {
    long countByPublishedAtIsNull();

    @Query(value = """
            select * from outbox_events where published_at is null
            order by occurred_at limit :size for update skip locked""", nativeQuery = true)
    List<OutboxEvent> lockBatch(@Param("size") int size);
}
