package com.nequi.franchises.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Body of {@code PUT .../products/{productId}/stock}: the new absolute stock. */
public record UpdateStockRequest(
        @NotNull @PositiveOrZero Long stock) {
}
