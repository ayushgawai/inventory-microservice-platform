package com.inventory;

import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Inventory;
import com.inventory.entity.Order;
import com.inventory.entity.OrderItem;
import com.inventory.entity.Product;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.OrderRepository;
import com.inventory.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class IntegrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Test
    void dataInitializer_loadsDemoData() {
        assertThat(productRepository.count()).isGreaterThan(0);
        assertThat(inventoryRepository.count()).isGreaterThan(0);
    }
}
