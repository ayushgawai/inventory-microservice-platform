package com.inventory.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class StockAdjustRequest {
    @NotNull(message = "Quantity change is required")
    @Min(value = -999999, message = "Quantity change is too low")
    private Integer quantityChange;

    @NotNull(message = "Reason is required")
    private String reason;
}
