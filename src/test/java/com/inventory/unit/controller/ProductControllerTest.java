package com.inventory.unit.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.controller.ProductController;
import com.inventory.dto.request.CreateProductRequest;
import com.inventory.dto.response.ApiResponse;
import com.inventory.dto.response.ProductResponse;
import com.inventory.entity.Product;
import com.inventory.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(org.springframework.test.context.junit.jupiter.SpringExtension.class)
@WebMvcTest(ProductController.class)
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void listProducts_success() throws Exception {
        ProductResponse pr = new ProductResponse(UUID.randomUUID(), "S1", "N1", "D", BigDecimal.TEN, "Cat", null, null);
        Page<ProductResponse> page = new PageImpl<>(List.of(pr));
        when(productService.listProducts(any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/products"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.content", hasSize(1)));
    }

    @Test
    void getProduct_success() throws Exception {
        UUID id = UUID.randomUUID();
        ProductResponse pr = new ProductResponse(id, "S1", "N1", "D", BigDecimal.TEN, "Cat", null, null);
        when(productService.getProduct(id)).thenReturn(pr);

        mockMvc.perform(get("/api/v1/products/" + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.sku").value("S1"));
    }

    @Test
    void getProduct_notFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.getProduct(id)).thenThrow(new com.inventory.exception.NotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/products/" + id))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void createProduct_success() throws Exception {
        UUID id = UUID.randomUUID();
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("NEW");
        req.setName("Product");
        req.setPrice(new BigDecimal("10.00"));
        ProductResponse pr = new ProductResponse(id, "NEW", "Product", null, new BigDecimal("10.00"), null, null, null);
        when(productService.createProduct(any())).thenReturn(pr);

        mockMvc.perform(post("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("Product created"));
    }

    @Test
    void createProduct_validationError() throws Exception {
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("");
        req.setName(null);
        req.setPrice(null);

        mockMvc.perform(post("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void updateProduct_success() throws Exception {
        UUID id = UUID.randomUUID();
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("UPD");
        req.setName("Updated");
        req.setPrice(new BigDecimal("20.00"));
        ProductResponse pr = new ProductResponse(id, "UPD", "Updated", null, new BigDecimal("20.00"), null, null, null);
        when(productService.updateProduct(eq(id), any())).thenReturn(pr);

        mockMvc.perform(put("/api/v1/products/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Product updated"));
    }

    @Test
    void deleteProduct_success() throws Exception {
        UUID id = UUID.randomUUID();
        doNothing().when(productService).deleteProduct(id);

        mockMvc.perform(delete("/api/v1/products/" + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Product deleted"));
    }
}
