package com.inventory.dto.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OrderFailedEvent {
    private UUID eventId;
    private UUID orderId;
    private String orderNumber;
    private String reason;
    private LocalDateTime timestamp;
}
