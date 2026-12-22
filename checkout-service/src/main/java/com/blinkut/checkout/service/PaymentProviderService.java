package com.blinkut.checkout.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class PaymentProviderService {
    private static final Logger log = LoggerFactory.getLogger(PaymentProviderService.class);
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final CheckoutSagaService sagaService;

    @Value("${PAYMENT_WEBHOOK_URL:http://localhost:8082/api/payments/webhook}")
    private String webhookUrl;

    @Value("${WEBHOOK_SECRET:whsec_aiopen_r2_test}")
    private String webhookSecret;

    @Value("${PAYMENT_DELAY_MS:750}")
    private long paymentDelayMs;

    @Value("${PAYMENT_FAIL_RATE:0.1}")
    private double paymentFailRate;

    public PaymentProviderService(RestTemplate restTemplate, ObjectMapper objectMapper,
                                  CheckoutSagaService sagaService) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.sagaService = sagaService;
    }

    @Async
    public void submit(String orderId, String correlationId) {
        try {
            Thread.sleep(paymentDelayMs);
            String status = ThreadLocalRandom.current().nextDouble() < paymentFailRate
                    ? "FAILED" : "SUCCEEDED";
            String rawBody = objectMapper.writeValueAsString(Map.of(
                    "order_id", orderId,
                    "status", status,
                    "provider", "mock"
            ));
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-signature", sign(rawBody));
            if (correlationId != null && !correlationId.isBlank()) {
                headers.set("X-Correlation-Id", correlationId);
            }
            restTemplate.postForEntity(webhookUrl, new HttpEntity<>(rawBody, headers), String.class);
        } catch (Exception e) {
            log.error("Mock payment provider failed for order {}", orderId, e);
            sagaService.applyPaymentResult(orderId, "FAILED");
        }
    }

    public void submit(String orderId) {
        submit(orderId, null);
    }

    private String sign(String rawBody) throws Exception {
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return "t-" + timestamp + ", v1-" + hex;
    }
}
