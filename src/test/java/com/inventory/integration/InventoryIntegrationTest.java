package com.inventory.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.entity.Inventory;
import com.inventory.entity.Product;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        Product product = Product.builder()
            .sku("INT-SKU-" + UUID.randomUUID().toString().substring(0, 6))
            .name("Integration Test Product")
            .description("For integration tests")
            .price(new BigDecimal("49.99"))
            .category("Test")
            .build();
        Product saved = productRepository.save(product);
        Inventory inventory = Inventory.builder()
            .productId(saved.getId())
            .quantity(100)
            .reservedQuantity(0)
            .reorderThreshold(20)
            .build();
        inventoryRepository.save(inventory);
    }

    @Test
    void createProduct_andRetrieve() throws Exception {
        String json = """
            {"sku":"INT-PROD-1","name":"New Product","description":"Desc","price":19.99,"category":"Test"}
            """;
        mockMvc.perform(post("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.sku").value("INT-PROD-1"));
    }

    @Test
    void getProduct_returnsProduct() throws Exception {
        List<Product> products = productRepository.findAll();
        UUID id = products.get(0).getId();
        mockMvc.perform(get("/api/v1/products/" + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.sku").value(products.get(0).getSku()));
    }

    @Test
    void inventoryFlow_adjustAndCheck() throws Exception {
        List<Product> products = productRepository.findAll();
        Product p = products.get(0);
        UUID productId = p.getId();

        String adjustJson = "{\"quantityChange\": -30, \"reason\": \"sale\"}";
        mockMvc.perform(put("/api/v1/inventory/" + productId + "/adjust")
                .contentType(MediaType.APPLICATION_JSON)
                .content(adjustJson))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.quantity").value(70));
    }

    @Test
    void lowStockAlert_endpoint() throws Exception {
        String json = "{\"quantityChange\": -100, \"reason\": \"test\"}";
        UUID productId = productRepository.findAll().get(0).getId();
        mockMvc.perform(put("/api/v1/inventory/" + productId + "/adjust")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/inventory/alerts/low-stock"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void productCrud_flow() throws Exception {
        String createJson = "{\"sku\":\"CRUD-1\",\"name\":\"CRUD Product\",\"description\":\"Test\",\"price\":15.00,\"category\":\"Cat\"}";
        String location = mockMvc.perform(post("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createJson))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.sku").value("CRUD-1"))
            .andReturn().getResponse().getHeader("Location");

        String id = location.substring(location.lastIndexOf("/") + 1);
        mockMvc.perform(get("/api/v1/products/" + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("CRUD Product"));

        String updateJson = "{\"sku\":\"CRUD-1\",\"name\":\"Updated\",\"description\":\"New\",\"price\":20.00,\"category\":\"Cat\"}";
        mockMvc.perform(put("/api/v1/products/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("Updated"));

        mockMvc.perform(delete("/api/v1/products/" + id))
            .andExpect(status().isOk());
    }
}
