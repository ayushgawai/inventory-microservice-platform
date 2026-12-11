package com.inventory.integration;

import com.inventory.dto.event.LowStockAlertEvent;
import com.inventory.dto.event.OrderCreatedEvent;
import com.inventory.dto.event.OrderFailedEvent;
import com.inventory.dto.event.StockChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@EmbeddedKafka(partitions = 1, topics = {"orders", "stock-changes", "low-stock-alerts"})
@DirtiesContext
class KafkaEventTest {

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    private static final List<StockChangedEvent> stockEvents = new ArrayList<>();
    private static final List<LowStockAlertEvent> lowStockEvents = new ArrayList<>();
    private static final List<OrderCreatedEvent> orderEvents = new ArrayList<>();
    private static CountDownLatch stockLatch = new CountDownLatch(1);
    private static CountDownLatch lowStockLatch = new CountDownLatch(1);
    private static CountDownLatch orderLatch = new CountDownLatch(1);

    @KafkaListener(topics = "stock-changes", groupId = "test-group")
    public void listenStock(StockChangedEvent event) {
        stockEvents.add(event);
        stockLatch.countDown();
    }

    @KafkaListener(topics = "low-stock-alerts", groupId = "test-group")
    public void listenLowStock(LowStockAlertEvent event) {
        lowStockEvents.add(event);
        lowStockLatch.countDown();
    }

    @KafkaListener(topics = "orders", groupId = "test-group")
    public void listenOrder(OrderCreatedEvent event) {
        orderEvents.add(event);
        orderLatch.countDown();
    }

    @Test
    void publishStockChangedEvent() throws InterruptedException {
        StockChangedEvent event = new StockChangedEvent(
            UUID.randomUUID(), UUID.randomUUID(), 100, 150, 10, "restock", LocalDateTime.now()
        );
        kafkaTemplate.send("stock-changes", event.getProductId().toString(), event);
        assertThat(stockLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(stockEvents).hasSize(1);
        assertThat(stockEvents.get(0).getNewQuantity()).isEqualTo(150);
    }

    @Test
    void publishLowStockAlertEvent() throws InterruptedException {
        lowStockLatch = new CountDownLatch(1);
        LowStockAlertEvent event = new LowStockAlertEvent(
            UUID.randomUUID(), UUID.randomUUID(), 5, 20, "SKU-1", "Product", LocalDateTime.now()
        );
        kafkaTemplate.send("low-stock-alerts", event.getProductId().toString(), event);
        assertThat(lowStockLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(lowStockEvents).hasSize(1);
        assertThat(lowStockEvents.get(0).getCurrentQuantity()).isEqualTo(5);
    }

    @Test
    void publishOrderCreatedEvent() throws InterruptedException {
        orderLatch = new CountDownLatch(1);
        OrderCreatedEvent event = new OrderCreatedEvent(
            UUID.randomUUID(), UUID.randomUUID(), "ORD-1", "cust-1", new BigDecimal("100.00"), "key-1", LocalDateTime.now()
        );
        kafkaTemplate.send("orders", event.getOrderId().toString(), event);
        assertThat(orderLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(orderEvents).hasSize(1);
        assertThat(orderEvents.get(0).getOrderNumber()).isEqualTo("ORD-1");
    }
}
