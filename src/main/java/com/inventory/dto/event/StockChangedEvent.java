package com.inventory.dto.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class StockChangedEvent {
    private UUID eventId;
    private UUID productId;
    private Integer previousQuantity;
    private Integer newQuantity;
    private Integer reservedQuantity;
    private String reason;
    private LocalDateTime timestamp;
}
