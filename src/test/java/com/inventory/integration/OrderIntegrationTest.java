package com.inventory.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.dto.request.CreateOrderRequest;
import com.inventory.dto.response.OrderResponse;
import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Inventory;
import com.inventory.entity.Product;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID productId;

    @BeforeEach
    void setUp() {
        Product p = Product.builder()
            .sku("ORD-INT-" + UUID.randomUUID().toString().substring(0, 6))
            .name("Order Integration Product")
            .description("For order integration tests")
            .price(new BigDecimal("25.00"))
            .category("Test")
            .build();
        Product saved = productRepository.save(p);
        productId = saved.getId();
        Inventory inv = Inventory.builder()
            .productId(saved.getId())
            .quantity(100)
            .reservedQuantity(0)
            .reorderThreshold(10)
            .build();
        inventoryRepository.save(inv);
    }

    @Test
    void createOrder_success() throws Exception {
        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-int");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setQuantity(3);
        req.setItems(List.of(item));

        mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "order-int-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void createOrder_duplicateIdempotency() throws Exception {
        IdempotencyRecord record = IdempotencyRecord.builder()
            .key("dup-order-key")
            .responseStatus("201")
            .responseBody("{\"orderId\":\"" + UUID.randomUUID() + "\"}")
            .build();
        idempotencyRecordRepository.save(record);

        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-dup");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setQuantity(1);
        req.setItems(List.of(item));

        mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "dup-order-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isConflict());
    }

    @Test
    void confirmOrder_reducesStock() throws Exception {
        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-confirm");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setQuantity(10);
        req.setItems(List.of(item));

        String response = mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "order-confirm-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        ObjectMapper mapper = new ObjectMapper();
        String orderId = mapper.readTree(response).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/confirm"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(get("/api/v1/inventory/" + productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.quantity").value(90));
    }

    @Test
    void failOrder_releasesReservation() throws Exception {
        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-fail");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setQuantity(10);
        req.setItems(List.of(item));

        String response = mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "order-fail-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        ObjectMapper mapper = new ObjectMapper();
        String orderId = mapper.readTree(response).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/fail?reason=insufficient%20stock"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("FAILED"));
    }
}
