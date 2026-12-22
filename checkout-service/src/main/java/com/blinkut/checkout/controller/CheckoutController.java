package com.blinkut.checkout.controller;

import com.blinkut.checkout.security.WebhookSignatureVerifier;
import com.blinkut.checkout.service.CheckoutOutboxPublisher;
import com.blinkut.checkout.service.CheckoutSagaService;
import com.blinkut.checkout.service.PaymentProviderService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.slf4j.MDC;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class CheckoutController {
    private final WebhookSignatureVerifier verifier;
    private final ObjectMapper objectMapper;
    private final CheckoutSagaService sagaService;
    private final PaymentProviderService paymentProvider;
    private final CheckoutOutboxPublisher outboxPublisher;

    public CheckoutController(WebhookSignatureVerifier verifier, ObjectMapper objectMapper,
                              CheckoutSagaService sagaService, PaymentProviderService paymentProvider,
                              CheckoutOutboxPublisher outboxPublisher) {
        this.verifier = verifier;
        this.objectMapper = objectMapper;
        this.sagaService = sagaService;
        this.paymentProvider = paymentProvider;
        this.outboxPublisher = outboxPublisher;
    }

    @PostMapping("/checkout")
    public ResponseEntity<?> checkout(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                      @RequestBody Map<String, String> body) {
        try {
            var creation = sagaService.createOrderResult(body.get("reservation_id"), idempotencyKey);
            var order = creation.order();
            if (creation.created() && "PAYMENT_PENDING".equals(order.getStatus())) {
                paymentProvider.submit(order.getId(), MDC.get("correlationId"));
            }
            return ResponseEntity.ok(Map.of("id", order.getId(), "status", order.getStatus()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<?> getOrder(@PathVariable String id) {
        try {
            var order = sagaService.getOrder(id);
            return ResponseEntity.ok(Map.of(
                    "id", order.getId(), "status", order.getStatus(),
                    "reservation_id", order.getReservationId()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/payments/webhook")
    public ResponseEntity<?> paymentWebhook(@RequestHeader("x-signature") String signature,
                                            @RequestBody String rawBody) {
        if (!verifier.verify(signature, rawBody)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid signature"));
        }
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String orderId = root.path("order_id").asText();
            String paymentStatus = root.path("status").asText("SUCCEEDED");
            var order = sagaService.applyPaymentResult(orderId, paymentStatus);
            return ResponseEntity.ok(Map.of("status", order.getStatus()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/internal/outbox/replay")
    public ResponseEntity<?> replayOutbox() {
        return ResponseEntity.ok(Map.of("replayed", outboxPublisher.replayAllOutbox()));
    }
}
