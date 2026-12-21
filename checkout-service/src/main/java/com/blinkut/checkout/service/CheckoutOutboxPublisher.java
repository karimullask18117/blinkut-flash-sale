package com.blinkut.checkout.service;

import com.blinkut.checkout.entity.CheckoutOutboxEvent;
import com.blinkut.checkout.repository.CheckoutOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

@Service
public class CheckoutOutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(CheckoutOutboxPublisher.class);
    private final CheckoutOutboxRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public CheckoutOutboxPublisher(CheckoutOutboxRepository repository,
                                   KafkaTemplate<String, String> kafkaTemplate) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void publishOutbox() {
        for (CheckoutOutboxEvent event : repository.findTop100ByPublishedFalseOrderByCreatedAtAsc()) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload())
                        .get(2, TimeUnit.SECONDS);
                event.setPublished(true);
                repository.save(event);
            } catch (Exception e) {
                log.error("Failed to publish checkout outbox event {}", event.getEventId(), e);
            }
        }
    }

    public int replayAllOutbox() {
        var events = repository.findAllByOrderByCreatedAtAsc();
        for (CheckoutOutboxEvent event : events) {
            kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload());
        }
        return events.size();
    }
}
