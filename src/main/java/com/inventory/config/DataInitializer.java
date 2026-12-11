package com.inventory.config;

import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Inventory;
import com.inventory.entity.Order;
import com.inventory.entity.Product;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.OrderRepository;
import com.inventory.repository.ProductRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Configuration
public class DataInitializer {

    @Bean
    public CommandLineRunner initData(ProductRepository productRepository,
                                      InventoryRepository inventoryRepository,
                                      OrderRepository orderRepository,
                                      IdempotencyRecordRepository idempotencyRecordRepository) {
        return args -> {
            if (productRepository.count() > 0) return;

            Product p1 = Product.builder()
                .sku("PROD-001")
                .name("Wireless Mouse")
                .description("Ergonomic wireless mouse with USB receiver")
                .price(new BigDecimal("29.99"))
                .category("Electronics")
                .build();

            Product p2 = Product.builder()
                .sku("PROD-002")
                .name("Mechanical Keyboard")
                .description("RGB mechanical gaming keyboard")
                .price(new BigDecimal("89.99"))
                .category("Electronics")
                .build();

            Product p3 = Product.builder()
                .sku("PROD-003")
                .name("USB-C Cable")
                .description("Braided USB-C to USB-A cable, 2m")
                .price(new BigDecimal("12.99"))
                .category("Accessories")
                .build();

            List<Product> products = List.of(p1, p2, p3);
            productRepository.saveAll(products);

            Inventory i1 = Inventory.builder().productId(p1.getId()).quantity(150).reservedQuantity(10).reorderThreshold(20).version(0L).build();
            Inventory i2 = Inventory.builder().productId(p2.getId()).quantity(45).reservedQuantity(5).reorderThreshold(10).version(0L).build();
            Inventory i3 = Inventory.builder().productId(p3.getId()).quantity(8).reservedQuantity(2).reorderThreshold(30).version(0L).build();
            inventoryRepository.saveAll(List.of(i1, i2, i3));

            Order order = Order.builder()
                .orderNumber("ORD-DEMO-001")
                .status(Order.OrderStatus.CONFIRMED)
                .customerId("cust-001")
                .totalAmount(new BigDecimal("119.97"))
                .idempotencyKey("demo-idempotency-key")
                .build();
            OrderItem item = OrderItem.builder()
                .order(order)
                .productId(p1.getId())
                .quantity(2)
                .unitPrice(p1.getPrice())
                .subtotal(p1.getPrice().multiply(BigDecimal.valueOf(2)))
                .build();
            order.getItems().add(item);
            orderRepository.save(order);

            IdempotencyRecord record = IdempotencyRecord.builder()
                .key("demo-idempotency-key")
                .responseStatus("201")
                .responseBody("{\"orderId\":\"" + order.getId() + "\"}")
                .build();
            idempotencyRecordRepository.save(record);
        };
    }
}
