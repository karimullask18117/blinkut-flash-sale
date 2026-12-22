package com.blinkut.checkout.service;

import com.blinkut.checkout.entity.CheckoutOutboxEvent;
import com.blinkut.checkout.entity.OrderEntity;
import com.blinkut.checkout.repository.CheckoutOutboxRepository;
import com.blinkut.checkout.repository.OrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class CheckoutSagaService {
    private static final Logger log = LoggerFactory.getLogger(CheckoutSagaService.class);
    private final OrderRepository orderRepository;
    private final CheckoutOutboxRepository outboxRepository;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${INVENTORY_SERVICE_URL:http://localhost:8081}")
    private String inventoryUrl;

    @Value("${PAYMENT_TIMEOUT_SECONDS:30}")
    private long paymentTimeoutSeconds;

    public CheckoutSagaService(OrderRepository orderRepository,
                               CheckoutOutboxRepository outboxRepository,
                               RestTemplate restTemplate,
                               ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public record CreateOrderResult(OrderEntity order, boolean created) {
    }

    public CreateOrderResult createOrderResult(String reservationId, String idempotencyKey) {
        if (reservationId == null || reservationId.isBlank()) {
            throw new IllegalArgumentException("reservation_id is required");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key is required");
        }

        var existing = orderRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return new CreateOrderResult(existing.get(), false);
        }

        OrderEntity order = new OrderEntity(
                UUID.randomUUID().toString(), reservationId, idempotencyKey, "PAYMENT_PENDING");
        try {
            return new CreateOrderResult(insertOrder(order), true);
        } catch (DataIntegrityViolationException e) {
            OrderEntity winner = orderRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException(
                            "Idempotency-Key race could not be resolved", e));
            return new CreateOrderResult(winner, false);
        }
    }

    public OrderEntity createOrder(String reservationId, String idempotencyKey) {
        return createOrderResult(reservationId, idempotencyKey).order();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OrderEntity insertOrder(OrderEntity order) {
        orderRepository.saveAndFlush(order);
        writeOutbox(order, "CheckoutStarted");
        return order;
    }

    public OrderEntity getOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found"));
    }

    @Transactional
    public OrderEntity applyPaymentResult(String orderId, String paymentStatus) {
        OrderEntity order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found"));
        if ("CONFIRMED".equals(order.getStatus()) || "FAILED".equals(order.getStatus())) {
            return order;
        }

        boolean succeeded = "SUCCEEDED".equalsIgnoreCase(paymentStatus);
        if (succeeded) {
            try {
                restTemplate.postForEntity(
                        inventoryUrl + "/api/internal/reservations/" + order.getReservationId() + "/confirm",
                        null, String.class);
                order.setStatus("CONFIRMED");
            } catch (Exception confirmError) {
                log.warn("Inventory confirm failed for order {}; attempting compensation", orderId, confirmError);
                try {
                    restTemplate.postForEntity(
                            inventoryUrl + "/api/internal/reservations/" + order.getReservationId() + "/release",
                            null, String.class);
                    order.setStatus("FAILED");
                } catch (Exception releaseError) {
                    log.error("Inventory compensation failed for order {}", orderId, releaseError);
                    order.setStatus("FAILED");
                }
            }
        } else {
            try {
                restTemplate.postForEntity(
                        inventoryUrl + "/api/internal/reservations/" + order.getReservationId() + "/release",
                        null, String.class);
            } catch (Exception releaseError) {
                log.error("Inventory release failed for order {}", orderId, releaseError);
            }
            order.setStatus("FAILED");
        }

        orderRepository.save(order);
        writeOutbox(order, "CONFIRMED".equals(order.getStatus()) ? "OrderConfirmed" : "OrderFailed");
        return order;
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void expireTimedOutPayments() {
        Instant cutoff = Instant.now().minusSeconds(paymentTimeoutSeconds);
        for (OrderEntity order : orderRepository.findByStatusAndCreatedAtBefore("PAYMENT_PENDING", cutoff)) {
            applyPaymentResult(order.getId(), "FAILED");
        }
    }

    private void writeOutbox(OrderEntity order, String eventType) {
        try {
            String eventId = UUID.randomUUID().toString();
            String payload = objectMapper.writeValueAsString(Map.of(
                    "event_id", eventId,
                    "event_type", eventType,
                    "aggregate_key", order.getId(),
                    "order_id", order.getId(),
                    "reservation_id", order.getReservationId(),
                    "status", order.getStatus(),
                    "occurred_at", Instant.now().toString()
            ));
            outboxRepository.save(new CheckoutOutboxEvent(
                    eventId, "order.events", order.getId(), eventType, payload));
        } catch (Exception e) {
            throw new IllegalStateException("Could not serialize checkout outbox event", e);
        }
    }
}
