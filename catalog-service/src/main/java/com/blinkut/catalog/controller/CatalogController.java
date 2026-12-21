package com.blinkut.catalog.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Duration;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private static final Logger log = LoggerFactory.getLogger(CatalogController.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper = new ObjectMapper();

    public CatalogController(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @KafkaListener(topics = "inventory.events", groupId = "catalog-read-model")
    public void onInventoryEvent(String payload) {
        String eventId = payload;
        try {
            JsonNode node = mapper.readTree(payload);
            eventId = node.path("event_id").asText(payload);
            Boolean claimed = redis.opsForValue().setIfAbsent(
                    "catalog:processed:" + eventId, "1", Duration.ofDays(7));
            if (!Boolean.TRUE.equals(claimed)) {
                return;
            }
            String storeId = node.path("store_id").asText();
            String productId = node.path("product_id").asText();
            if (node.has("available_stock")) {
                redis.opsForHash().put("catalog:store:" + storeId, productId, String.valueOf(node.path("available_stock").asInt()));
            }
        } catch (Exception e) {
            redis.delete("catalog:processed:" + eventId);
            log.error("Failed to apply inventory event to catalog read model: {}", payload, e);
        }
    }

    @GetMapping("/stores/{storeId}/products")
    public List<Map<String, Object>> getStoreProducts(@PathVariable String storeId) {
        Map<Object, Object> entries = redis.opsForHash().entries("catalog:store:" + storeId);
        List<Map<String, Object>> result = new ArrayList<>();
        entries.forEach((k, v) -> result.add(Map.of(
                "store_id", storeId,
                "product_id", String.valueOf(k),
                "available_stock", Integer.parseInt(String.valueOf(v))
        )));
        return result;
    }

    // M5: Virtual Waiting Room enqueue
    @PostMapping("/waiting-room/{productId}/join")
    public Map<String, Object> joinWaitingRoom(@PathVariable String productId, @RequestParam String userId) {
        String key = "queue:flash:" + productId;
        Long position = redis.opsForList().rightPush(key, userId);
        return Map.of("product_id", productId, "user_id", userId, "position", position != null ? position : 1);
    }
}
