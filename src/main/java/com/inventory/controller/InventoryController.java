package com.inventory.controller;

import com.inventory.dto.request.StockAdjustRequest;
import com.inventory.dto.response.ApiResponse;
import com.inventory.dto.response.InventoryResponse;
import com.inventory.dto.response.PageResponse;
import com.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<InventoryResponse>>> listAll(Pageable pageable) {
        Page<InventoryResponse> page = inventoryService.listAllInventory(pageable);
        return ResponseEntity.ok(ApiResponse.success(PageResponse.of(page)));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ApiResponse<InventoryResponse>> getInventory(@PathVariable UUID productId) {
        return ResponseEntity.ok(ApiResponse.success(inventoryService.getInventory(productId)));
    }

    @PutMapping("/{productId}/adjust")
    public ResponseEntity<ApiResponse<InventoryResponse>> adjustStock(
            @PathVariable UUID productId,
            @RequestParam(required = false) String idempotencyKey,
            @Valid @RequestBody StockAdjustRequest request) {
        InventoryResponse response = inventoryService.adjustStock(productId, request.getQuantityChange(), request.getReason(), idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success("Stock adjusted", response));
    }

    @GetMapping("/alerts/low-stock")
    public ResponseEntity<ApiResponse<?>> lowStockAlerts() {
        return ResponseEntity.ok(ApiResponse.success("Low stock alerts", inventoryService.checkLowStock()));
    }
}
