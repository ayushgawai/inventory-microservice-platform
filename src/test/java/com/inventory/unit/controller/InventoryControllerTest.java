package com.inventory.unit.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.controller.InventoryController;
import com.inventory.dto.request.StockAdjustRequest;
import com.inventory.dto.response.ApiResponse;
import com.inventory.dto.response.InventoryResponse;
import com.inventory.service.InventoryService;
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
@WebMvcTest(InventoryController.class)
class InventoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InventoryService inventoryService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void getInventory_success() throws Exception {
        UUID productId = UUID.randomUUID();
        InventoryResponse response = new InventoryResponse(
            UUID.randomUUID(), productId, 100, 10, 90, 20, false, 0L, null, null
        );
        when(inventoryService.getInventory(productId)).thenReturn(response);

        mockMvc.perform(get("/api/v1/inventory/" + productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.quantity").value(100));
    }

    @Test
    void adjustStock_success() throws Exception {
        UUID productId = UUID.randomUUID();
        InventoryResponse response = new InventoryResponse(
            UUID.randomUUID(), productId, 150, 10, 140, 20, false, 1L, null, null
        );
        when(inventoryService.adjustStock(eq(productId), any(), any(), any())).thenReturn(response);

        StockAdjustRequest req = new StockAdjustRequest();
        req.setQuantityChange(50);
        req.setReason("restock");

        mockMvc.perform(put("/api/v1/inventory/" + productId + "/adjust")
                .param("idempotencyKey", "key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.quantity").value(150));
    }

    @Test
    void listAllInventory_paginated() throws Exception {
        InventoryResponse ir = new InventoryResponse(UUID.randomUUID(), UUID.randomUUID(), 100, 0, 100, 20, false, 0L, null, null);
        Page<InventoryResponse> page = new PageImpl<>(List.of(ir));
        when(inventoryService.listAllInventory(any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/inventory"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.content", hasSize(1)));
    }
}
