package com.inventory.dto.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LowStockAlertEvent {
    private UUID eventId;
    private UUID productId;
    private Integer currentQuantity;
    private Integer reorderThreshold;
    private String productSku;
    private String productName;
    private LocalDateTime timestamp;
}
