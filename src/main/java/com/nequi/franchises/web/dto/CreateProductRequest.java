package com.nequi.franchises.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST .../branches/{branchId}/products}.
 *
 * @param name  product name, unique inside the branch
 * @param stock initial stock, zero or more
 */
public record CreateProductRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull @PositiveOrZero Long stock) {
}
