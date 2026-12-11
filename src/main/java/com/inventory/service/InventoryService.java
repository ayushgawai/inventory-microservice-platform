package com.inventory.service;

import com.inventory.dto.event.LowStockAlertEvent;
import com.inventory.dto.event.StockChangedEvent;
import com.inventory.dto.response.InventoryResponse;
import com.inventory.entity.Inventory;
import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Product;
import com.inventory.exception.DuplicateRequestException;
import com.inventory.exception.InsufficientStockException;
import com.inventory.exception.NotFoundException;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.ProductRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@Transactional
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final ProductRepository productRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public InventoryService(InventoryRepository inventoryRepository,
                            ProductRepository productRepository,
                            IdempotencyRecordRepository idempotencyRecordRepository,
                            KafkaTemplate<String, Object> kafkaTemplate) {
        this.inventoryRepository = inventoryRepository;
        this.productRepository = productRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Transactional(readOnly = true)
    public InventoryResponse getInventory(UUID productId) {
        Inventory inventory = inventoryRepository.findByProductId(productId)
            .orElseThrow(() -> new NotFoundException("Inventory not found for product: " + productId));
        Product product = productRepository.findById(productId)
            .orElseThrow(() -> new NotFoundException("Product not found: " + productId));
        return toResponse(inventory, product);
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<InventoryResponse> listAllInventory(org.springframework.data.domain.Pageable pageable) {
        return inventoryRepository.findAll(pageable).map(inv -> {
            Product product = productRepository.findById(inv.getProductId()).orElse(null);
            return toResponse(inv, product);
        });
    }

    public InventoryResponse adjustStock(UUID productId, Integer quantityChange, String reason, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            if (idempotencyRecordRepository.existsByKey(idempotencyKey)) {
                throw new DuplicateRequestException("Duplicate adjustment request: " + idempotencyKey);
            }
        }

        Inventory inventory = inventoryRepository.findByProductId(productId)
            .orElseThrow(() -> new NotFoundException("Inventory not found for product: " + productId));
        Product product = productRepository.findById(productId)
            .orElseThrow(() -> new NotFoundException("Product not found: " + productId));

        int previousQuantity = inventory.getQuantity();
        int newQuantity = previousQuantity + quantityChange;
        if (newQuantity < 0) {
            throw new InsufficientStockException("Stock cannot go below zero");
        }

        inventory.setQuantity(newQuantity);
        Inventory saved = inventoryRepository.save(inventory);

        StockChangedEvent event = new StockChangedEvent(
            UUID.randomUUID(), productId, previousQuantity, newQuantity,
            saved.getReservedQuantity(), reason, LocalDateTime.now()
        );
        kafkaTemplate.send("stock-changes", productId.toString(), event);

        if (newQuantity <= saved.getReorderThreshold()) {
            LowStockAlertEvent alert = new LowStockAlertEvent(
                UUID.randomUUID(), productId, newQuantity, saved.getReorderThreshold(),
                product.getSku(), product.getName(), LocalDateTime.now()
            );
            kafkaTemplate.send("low-stock-alerts", productId.toString(), alert);
        }

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord record = IdempotencyRecord.builder()
                .key(idempotencyKey)
                .responseStatus("200")
                .responseBody("{\"productId\":\"" + productId + "\",\"newQuantity\":" + newQuantity + "}")
                .build();
            idempotencyRecordRepository.save(record);
        }

        return toResponse(saved, product);
    }

    public boolean checkAvailability(UUID productId, Integer requiredQuantity) {
        Inventory inventory = inventoryRepository.findByProductId(productId).orElse(null);
        if (inventory == null) {
            return false;
        }
        return inventory.getQuantity() - inventory.getReservedQuantity() >= requiredQuantity;
    }

    @Transactional(readOnly = true)
    public java.util.List<InventoryResponse> checkLowStock() {
        return inventoryRepository.findAll().stream()
            .filter(inv -> inv.getQuantity() <= inv.getReorderThreshold())
            .map(inv -> {
                Product product = productRepository.findById(inv.getProductId()).orElse(null);
                return toResponse(inv, product);
            })
            .toList();
    }

    private InventoryResponse toResponse(Inventory inventory, Product product) {
        Integer available = inventory.getQuantity() - inventory.getReservedQuantity();
        return new InventoryResponse(
            inventory.getId(), inventory.getProductId(),
            inventory.getQuantity(), inventory.getReservedQuantity(), available,
            inventory.getReorderThreshold(), inventory.getQuantity() <= inventory.getReorderThreshold(),
            inventory.getVersion(), inventory.getCreatedAt(), inventory.getUpdatedAt()
        );
    }
}
