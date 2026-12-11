package com.inventory.unit.service;

import com.inventory.dto.request.CreateOrderRequest;
import com.inventory.dto.request.StockAdjustRequest;
import com.inventory.dto.event.LowStockAlertEvent;
import com.inventory.dto.event.StockChangedEvent;
import com.inventory.dto.response.InventoryResponse;
import com.inventory.dto.response.OrderResponse;
import com.inventory.dto.response.PageResponse;
import com.inventory.dto.response.ProductResponse;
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
import com.inventory.service.IdempotencyService;
import com.inventory.service.InventoryService;
import com.inventory.service.KafkaProducerService;
import com.inventory.service.OrderService;
import com.inventory.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private KafkaProducerService kafkaProducerService;

    private OrderService orderService;

    @Test
    void createOrder_success() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).sku("SKU-1").name("Test").price(new BigDecimal("29.99")).build();
        Inventory inventory = Inventory.builder().productId(productId).quantity(100).reservedQuantity(0).reorderThreshold(10).version(0L).build();

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(orderRepository.save(any(Order.class))).thenAnswer(i -> {
            Order o = (Order) i.getArgument(0);
            o.setId(UUID.randomUUID());
            return o;
        });
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(i -> i.getArgument(0));
        when(idempotencyRecordRepository.existsByKey(any())).thenReturn(false);

        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-001");
        CreateOrderRequest.OrderItemRequest itemReq = new CreateOrderRequest.OrderItemRequest();
        itemReq.setProductId(productId);
        itemReq.setQuantity(2);
        req.setItems(List.of(itemReq));

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        OrderResponse response = orderService.createOrder(req, "key-1");

        assertThat(response).isNotNull();
        assertThat(response.getOrderNumber()).startsWith("ORD-");
        verify(kafkaProducerService).publishOrderCreated(any());
        verify(idempotencyRecordRepository).save(any(IdempotencyRecord.class));
    }

    @Test
    void createOrder_duplicateIdempotency() {
        when(idempotencyRecordRepository.findByKey("dup-key")).thenReturn(Optional.of(IdempotencyRecord.builder().key("dup-key").build()));
        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-001");
        req.setItems(new ArrayList<>());

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        assertThatThrownBy(() -> orderService.createOrder(req, "dup-key"))
            .isInstanceOf(DuplicateRequestException.class);
    }

    @Test
    void createOrder_insufficientStock() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).sku("SKU-1").name("Test").price(new BigDecimal("29.99")).build();
        Inventory inventory = Inventory.builder().productId(productId).quantity(5).reservedQuantity(0).reorderThreshold(10).version(0L).build();

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));

        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-001");
        CreateOrderRequest.OrderItemRequest itemReq = new CreateOrderRequest.OrderItemRequest();
        itemReq.setProductId(productId);
        itemReq.setQuantity(10);
        req.setItems(List.of(itemReq));

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        assertThatThrownBy(() -> orderService.createOrder(req, "key-2"))
            .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void confirmOrder_success() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = Order.builder().id(orderId).orderNumber("ORD-1").status(Order.OrderStatus.PENDING).customerId("c").totalAmount(BigDecimal.TEN).idempotencyKey("k").build();
        OrderItem item = OrderItem.builder().order(order).productId(productId).quantity(2).unitPrice(BigDecimal.TEN).subtotal(new BigDecimal("20.00")).build();
        order.getItems().add(item);
        Inventory inventory = Inventory.builder().productId(productId).quantity(100).reservedQuantity(5).reorderThreshold(10).version(0L).build();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(i -> i.getArgument(0));

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        OrderResponse response = orderService.confirmOrder(orderId);
        assertThat(response.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void failOrder_releasesReservation() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = Order.builder().id(orderId).orderNumber("ORD-F").status(Order.OrderStatus.PENDING).customerId("c").totalAmount(BigDecimal.TEN).idempotencyKey("k").build();
        OrderItem item = OrderItem.builder().order(order).productId(productId).quantity(5).unitPrice(BigDecimal.TEN).subtotal(new BigDecimal("50.00")).build();
        order.getItems().add(item);
        Inventory inventory = Inventory.builder().productId(productId).quantity(100).reservedQuantity(10).reorderThreshold(10).version(0L).build();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));
        when(inventoryRepository.findByProductId(productId)).thenReturn(Optional.of(inventory));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(i -> i.getArgument(0));

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        OrderResponse response = orderService.failOrder(orderId, "stock");
        assertThat(response.getStatus()).isEqualTo("FAILED");
        verify(kafkaProducerService).publishOrderFailed(any());
    }

    @Test
    void getOrder_success() {
        UUID id = UUID.randomUUID();
        Order order = Order.builder().id(id).orderNumber("ORD-1").status(Order.OrderStatus.CONFIRMED).customerId("c").totalAmount(BigDecimal.TEN).idempotencyKey("k").build();
        when(orderRepository.findById(id)).thenReturn(Optional.of(order));

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        OrderResponse response = orderService.getOrder(id);
        assertThat(response.getOrderNumber()).isEqualTo("ORD-1");
    }

    @Test
    void getOrder_notFound() {
        UUID id = UUID.randomUUID();
        when(orderRepository.findById(id)).thenReturn(Optional.empty());

        orderService = new OrderService(orderRepository, productRepository, inventoryRepository, idempotencyRecordRepository, kafkaTemplate, kafkaProducerService);
        assertThatThrownBy(() -> orderService.getOrder(id))
            .isInstanceOf(NotFoundException.class);
    }
}
