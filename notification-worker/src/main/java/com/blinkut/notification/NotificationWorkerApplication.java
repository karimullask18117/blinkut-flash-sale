package com.blinkut.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;

@SpringBootApplication
public class NotificationWorkerApplication {
    private static final Logger log = LoggerFactory.getLogger(NotificationWorkerApplication.class);
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public NotificationWorkerApplication(KafkaTemplate<String, String> kafkaTemplate,
                                         StringRedisTemplate redis,
                                         ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public static void main(String[] args) {
        SpringApplication.run(NotificationWorkerApplication.class, args);
    }

    @KafkaListener(topics = "order.events", groupId = "notification-worker")
    public void onOrderEvent(String payload) {
        try {
            JsonNode event = objectMapper.readTree(payload);
            String eventId = event.path("event_id").asText(payload);
            Boolean claimed = redis.opsForValue().setIfAbsent(
                    "notification:processed:" + eventId, "1", Duration.ofDays(7));
            if (!Boolean.TRUE.equals(claimed)) {
                return;
            }
            log.info("Sending order notification: {}", payload);
        } catch (Exception e) {
            log.error("Notification failed, routing to DLQ: {}", payload, e);
            kafkaTemplate.send("order.events.dlq", payload);
        }
    }
}
