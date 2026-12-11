package com.inventory.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.dto.request.CreateOrderRequest;
import com.inventory.dto.request.StockAdjustRequest;
import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Product;
import com.inventory.repository.IdempotencyRecordRepository;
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
class IdempotencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID productId;

    @BeforeEach
    void setUp() {
        Product p = Product.builder()
            .sku("IDEMP-" + UUID.randomUUID().toString().substring(0, 6))
            .name("Idempotency Test Product")
            .description("For idempotency tests")
            .price(new BigDecimal("10.00"))
            .category("Test")
            .build();
        Product saved = productRepository.save(p);
        productId = saved.getId();
    }

    @Test
    void duplicateCreateOrder_returnsSameResponse() throws Exception {
        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("idemp-cust");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setQuantity(1);
        req.setItems(List.of(item));

        String response1 = mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "idempotency-test-key-123")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        String response2 = mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "idempotency-test-key-123")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isConflict())
            .andReturn().getResponse().getContentAsString();

        assertThat(idempotencyRecordRepository.count()).isEqualTo(1);
    }

    @Test
    void duplicateStockAdjust_returnsSameResponse() throws Exception {
        StockAdjustRequest req = new StockAdjustRequest();
        req.setQuantityChange(-5);
        req.setReason("test");

        mockMvc.perform(put("/api/v1/inventory/" + productId + "/adjust")
                .param("idempotencyKey", "stock-adjust-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/inventory/" + productId + "/adjust")
                .param("idempotencyKey", "stock-adjust-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isConflict());
    }
}
