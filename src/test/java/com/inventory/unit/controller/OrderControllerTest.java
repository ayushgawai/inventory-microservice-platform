package com.inventory.unit.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.controller.OrderController;
import com.inventory.dto.request.CreateOrderRequest;
import com.inventory.dto.response.ApiResponse;
import com.inventory.dto.response.OrderResponse;
import com.inventory.dto.response.PageResponse;
import com.inventory.service.OrderService;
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
@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createOrder_success() throws Exception {
        UUID id = UUID.randomUUID();
        OrderResponse response = new OrderResponse(id, "ORD-1", "PENDING", "cust-1", new BigDecimal("99.99"), "key-1", null, null);
        when(orderService.createOrder(any(), any())).thenReturn(response);

        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-1");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(UUID.randomUUID());
        item.setQuantity(2);
        req.setItems(List.of(item));

        mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.orderNumber").value("ORD-1"));
    }

    @Test
    void createOrder_duplicateIdempotency() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.createOrder(any(), eq("dup-key")))
            .thenThrow(new com.inventory.exception.DuplicateRequestException("Duplicate"));

        CreateOrderRequest req = new CreateOrderRequest();
        req.setCustomerId("cust-1");
        CreateOrderRequest.OrderItemRequest item = new CreateOrderRequest.OrderItemRequest();
        item.setProductId(UUID.randomUUID());
        item.setQuantity(1);
        req.setItems(List.of(item));

        mockMvc.perform(post("/api/v1/orders")
                .header("X-Idempotency-Key", "dup-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isConflict());
    }

    @Test
    void getOrder_success() throws Exception {
        UUID id = UUID.randomUUID();
        OrderResponse response = new OrderResponse(id, "ORD-1", "CONFIRMED", "cust-1", new BigDecimal("99.99"), "k", null, null);
        when(orderService.getOrder(id)).thenReturn(response);

        mockMvc.perform(get("/api/v1/orders/" + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void listOrders_paginated() throws Exception {
        OrderResponse or = new OrderResponse(UUID.randomUUID(), "ORD-1", "PENDING", "c", BigDecimal.TEN, "k", null, null);
        Page<OrderResponse> page = new PageImpl<>(List.of(or));
        when(orderService.listOrders(any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/orders"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content", hasSize(1)));
    }

    @Test
    void confirmOrder_success() throws Exception {
        UUID id = UUID.randomUUID();
        OrderResponse response = new OrderResponse(id, "ORD-1", "CONFIRMED", "c", BigDecimal.TEN, "k", null, null);
        when(orderService.confirmOrder(id)).thenReturn(response);

        mockMvc.perform(post("/api/v1/orders/" + id + "/confirm"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }
}
