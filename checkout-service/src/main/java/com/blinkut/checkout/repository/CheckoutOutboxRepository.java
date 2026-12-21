package com.blinkut.checkout.repository;

import com.blinkut.checkout.entity.CheckoutOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CheckoutOutboxRepository extends JpaRepository<CheckoutOutboxEvent, String> {
    List<CheckoutOutboxEvent> findTop100ByPublishedFalseOrderByCreatedAtAsc();
    List<CheckoutOutboxEvent> findAllByOrderByCreatedAtAsc();
}
