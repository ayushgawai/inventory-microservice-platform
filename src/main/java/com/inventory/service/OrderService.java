package com.inventory.service;

import com.inventory.dto.event.OrderCreatedEvent;
import com.inventory.dto.event.OrderFailedEvent;
import com.inventory.dto.request.CreateOrderRequest;
import com.inventory.dto.response.OrderResponse;
import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Inventory;
import com.inventory.entity.Order;
import com.inventory.entity.OrderItem;
import com.inventory.entity.Product;
import com.inventory.exception.DuplicateRequestException;
import com.inventory.exception.InsufficientStockException;
import com.inventory.exception.NotFoundException;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.OrderRepository;
import com.inventory.repository.ProductRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaProducerService kafkaProducerService;

    public OrderService(OrderRepository orderRepository,
                        ProductRepository productRepository,
                        InventoryRepository inventoryRepository,
                        IdempotencyRecordRepository idempotencyRecordRepository,
                        KafkaTemplate<String, Object> kafkaTemplate,
                        KafkaProducerService kafkaProducerService) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.kafkaProducerService = kafkaProducerService;
    }

    @Retryable(value = {ObjectOptimisticLockingFailureException.class}, maxAttempts = 3, backoff = @Backoff(delay = 100))
    public OrderResponse createOrder(CreateOrderRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord existing = idempotencyRecordRepository.findByKey(idempotencyKey).orElse(null);
            if (existing != null) {
                throw new DuplicateRequestException("Duplicate request with idempotency key: " + idempotencyKey);
            }
        }

        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (CreateOrderRequest.OrderItemRequest itemReq : request.getItems()) {
            Product product = productRepository.findById(itemReq.getProductId())
                .orElseThrow(() -> new NotFoundException("Product not found: " + itemReq.getProductId()));

            Inventory inventory = inventoryRepository.findByProductId(itemReq.getProductId())
                .orElseThrow(() -> new NotFoundException("Inventory not found for product: " + itemReq.getProductId()));

            if (!(inventory.getQuantity() - inventory.getReservedQuantity() >= itemReq.getQuantity())) {
                throw new InsufficientStockException("Insufficient stock for product: " + product.getSku());
            }

            BigDecimal subtotal = product.getPrice().multiply(BigDecimal.valueOf(itemReq.getQuantity()));
            totalAmount = totalAmount.add(subtotal);

            OrderItem item = OrderItem.builder()
                .productId(itemReq.getProductId())
                .quantity(itemReq.getQuantity())
                .unitPrice(product.getPrice())
                .subtotal(subtotal)
                .build();
            orderItems.add(item);
        }

        String orderNumber = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String key = idempotencyKey != null && !idempotencyKey.isBlank() ? idempotencyKey : UUID.randomUUID().toString();

        Order order = Order.builder()
            .orderNumber(orderNumber)
            .status(Order.OrderStatus.PENDING)
            .customerId(request.getCustomerId())
            .totalAmount(totalAmount.setScale(2, RoundingMode.HALF_UP))
            .idempotencyKey(key)
            .items(orderItems)
            .build();

        for (OrderItem item : orderItems) {
            item.setOrder(order);
        }

        Order saved = orderRepository.save(order);

        for (OrderItem item : orderItems) {
            Inventory inventory = inventoryRepository.findByProductId(item.getProductId()).orElse(null);
            if (inventory != null) {
                inventory.setReservedQuantity(inventory.getReservedQuantity() + item.getQuantity());
                inventoryRepository.save(inventory);
            }
        }

        OrderCreatedEvent event = new OrderCreatedEvent(
            UUID.randomUUID(), saved.getId(), saved.getOrderNumber(),
            saved.getCustomerId(), saved.getTotalAmount(), saved.getIdempotencyKey(),
            LocalDateTime.now()
        );
        kafkaProducerService.publishOrderCreated(event);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord record = IdempotencyRecord.builder()
                .key(idempotencyKey)
                .responseStatus("201")
                .responseBody("{\"orderId\":\"" + saved.getId() + "\",\"orderNumber\":\"" + saved.getOrderNumber() + "\"}")
                .build();
            idempotencyRecordRepository.save(record);
        }

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID id) {
        Order order = orderRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("Order not found with id: " + id));
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<OrderResponse> listOrders(String customerId, Pageable pageable) {
        if (customerId != null) {
            return orderRepository.findByCustomerId(customerId, pageable).map(this::toResponse);
        }
        return orderRepository.findAll(pageable).map(this::toResponse);
    }

    public OrderResponse confirmOrder(UUID orderId) {
        Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new NotFoundException("Order not found: " + orderId));
        order.setStatus(Order.OrderStatus.CONFIRMED);
        Order saved = orderRepository.save(order);

        for (OrderItem item : saved.getItems()) {
            Inventory inventory = inventoryRepository.findByProductId(item.getProductId()).orElse(null);
            if (inventory != null) {
                inventory.setQuantity(inventory.getQuantity() - item.getQuantity());
                inventory.setReservedQuantity(inventory.getReservedQuantity() - item.getQuantity());
                if (inventory.getQuantity() < 0) inventory.setQuantity(0);
                inventoryRepository.save(inventory);
            }
        }

        return toResponse(saved);
    }

    public OrderResponse failOrder(UUID orderId, String reason) {
        Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new NotFoundException("Order not found: " + orderId));
        order.setStatus(Order.OrderStatus.FAILED);
        Order saved = orderRepository.save(order);

        for (OrderItem item : saved.getItems()) {
            Inventory inventory = inventoryRepository.findByProductId(item.getProductId()).orElse(null);
            if (inventory != null) {
                inventory.setReservedQuantity(inventory.getReservedQuantity() - item.getQuantity());
                if (inventory.getReservedQuantity() < 0) inventory.setReservedQuantity(0);
                inventoryRepository.save(inventory);
            }
        }

        OrderFailedEvent event = new OrderFailedEvent(
            UUID.randomUUID(), saved.getId(), saved.getOrderNumber(),
            reason != null ? reason : "Insufficient stock", LocalDateTime.now()
        );
        kafkaProducerService.publishOrderFailed(event);

        return toResponse(saved);
    }

    private OrderResponse toResponse(Order order) {
        return new OrderResponse(
            order.getId(), order.getOrderNumber(), order.getStatus().name(),
            order.getCustomerId(), order.getTotalAmount(),
            order.getIdempotencyKey(), order.getCreatedAt(), order.getUpdatedAt()
        );
    }
}
