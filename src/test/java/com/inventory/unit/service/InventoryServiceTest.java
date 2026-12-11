package com.inventory.unit.service;

import com.inventory.dto.request.StockAdjustRequest;
import com.inventory.dto.event.LowStockAlertEvent;
import com.inventory.dto.event.StockChangedEvent;
import com.inventory.dto.response.InventoryResponse;
import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Inventory;
import com.inventory.entity.Product;
import com.inventory.exception.NotFoundException;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.ProductRepository;
import com.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Mock
    private org.springframework.kafka.core.KafkaTemplate<String, Object> kafkaTemplate;

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        inventoryService = new InventoryService(inventoryRepository, productRepository, idempotencyRecordRepository, kafkaTemplate);
    }

    @Test
    void getInventory_success() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().id(UUID.randomUUID()).productId(productId).quantity(100).reservedQuantity(10).reorderThreshold(20).version(0L).build();
        Product product = Product.builder().id(productId).sku("SKU-1").name("Test").price(BigDecimal.TEN).build();

        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InventoryResponse response = inventoryService.getInventory(productId);
        assertThat(response).isNotNull();
        assertThat(response.getProductId()).isEqualTo(productId);
        assertThat(response.getAvailableQuantity()).isEqualTo(90);
    }

    @Test
    void getInventory_notFound() {
        UUID productId = UUID.randomUUID();
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> inventoryService.getInventory(productId))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    void adjustStock_success_publishesEvent() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().id(UUID.randomUUID()).productId(productId).quantity(100).reservedQuantity(10).reorderThreshold(20).version(0L).build();
        Product product = Product.builder().id(productId).sku("SKU-1").name("Test").price(BigDecimal.TEN).build();

        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(i -> i.getArgument(0));

        InventoryResponse response = inventoryService.adjustStock(productId, 50, "restock", null);
        assertThat(response).isNotNull();
        assertThat(response.getQuantity()).isEqualTo(150);
        verify(kafkaTemplate).send(eq("stock-changes"), eq(productId.toString()), any(StockChangedEvent.class));
    }

    @Test
    void adjustStock_lowStock_publishesAlert() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().id(UUID.randomUUID()).productId(productId).quantity(10).reservedQuantity(0).reorderThreshold(20).version(0L).build();
        Product product = Product.builder().id(productId).sku("SKU-LOW").name("Low Stock").price(BigDecimal.TEN).build();

        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(i -> i.getArgument(0));

        InventoryResponse response = inventoryService.adjustStock(productId, -5, "sale", null);
        assertThat(response.getQuantity()).isEqualTo(5);
        assertThat(response.isLowStock()).isTrue();
        verify(kafkaTemplate).send(eq("low-stock-alerts"), eq(productId.toString()), any(LowStockAlertEvent.class));
    }

    @Test
    void adjustStock_duplicateIdempotency() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().id(UUID.randomUUID()).productId(productId).quantity(100).reservedQuantity(0).reorderThreshold(20).version(0L).build();
        Product product = Product.builder().id(productId).sku("SKU-1").name("Test").price(BigDecimal.TEN).build();

        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(idempotencyRecordRepository.existsByKey("dup-key")).thenReturn(true);

        assertThatThrownBy(() -> inventoryService.adjustStock(productId, 10, "test", "dup-key"))
            .isInstanceOf(com.inventory.exception.DuplicateRequestException.class);
    }

    @Test
    void adjustStock_negativeBelowZero() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().id(UUID.randomUUID()).productId(productId).quantity(5).reservedQuantity(0).reorderThreshold(20).version(0L).build();

        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(productRepository.findById(productId)).thenReturn(Product.builder().id(productId).sku("S").name("N").price(BigDecimal.TEN).build());

        assertThatThrownBy(() -> inventoryService.adjustStock(productId, -10, "oversell", null))
            .isInstanceOf(com.inventory.exception.InsufficientStockException.class);
    }

    @Test
    void checkAvailability_true() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().productId(productId).quantity(50).reservedQuantity(10).reorderThreshold(20).build();
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        assertThat(inventoryService.checkAvailability(productId, 30)).isTrue();
    }

    @Test
    void checkAvailability_false_insufficient() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = Inventory.builder().productId(productId).quantity(50).reservedQuantity(10).reorderThreshold(20).build();
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        assertThat(inventoryService.checkAvailability(productId, 50)).isFalse();
    }

    @Test
    void checkAvailability_notFound() {
        UUID productId = UUID.randomUUID();
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.empty());
        assertThat(inventoryService.checkAvailability(productId, 10)).isFalse();
    }

    @Test
    void checkLowStock_returnsOnlyLowStock() {
        Inventory low = Inventory.builder().id(UUID.randomUUID()).productId(UUID.randomUUID()).quantity(5).reservedQuantity(0).reorderThreshold(20).version(0L).build();
        Inventory ok = Inventory.builder().id(UUID.randomUUID()).productId(UUID.randomUUID()).quantity(100).reservedQuantity(0).reorderThreshold(20).version(0L).build();
        when(inventoryRepository.findAll()).thenReturn(List.of(low, ok));
        when(productRepository.findById(any())).thenReturn(Optional.of(Product.builder().sku("S").name("N").price(BigDecimal.TEN).build()));

        List<InventoryResponse> alerts = inventoryService.checkLowStock();
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).isLowStock()).isTrue();
    }
}
