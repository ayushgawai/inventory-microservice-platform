package com.inventory.service;

import com.inventory.dto.event.OrderCreatedEvent;
import com.inventory.dto.event.OrderFailedEvent;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class KafkaProducerService {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaProducerService(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishOrderCreated(OrderCreatedEvent event) {
        kafkaTemplate.send("orders", event.getOrderId().toString(), event);
    }

    public void publishOrderFailed(OrderFailedEvent event) {
        kafkaTemplate.send("orders", event.getOrderId().toString(), event);
    }
}
