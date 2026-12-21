package com.blinkut.inventory.repository;

import com.blinkut.inventory.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEvent, String> {
    List<OutboxEvent> findTop100ByPublishedFalseOrderByCreatedAtAsc();
    List<OutboxEvent> findAllByOrderByCreatedAtAsc();
}
