package com.nequi.franchises.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of the rename endpoints (franchise, branch and product):
 * {@code PUT .../franchises/{id}}, {@code PUT .../branches/{id}},
 * {@code PUT .../products/{id}}.
 */
public record RenameRequest(
        @NotBlank @Size(max = 120) String name) {
}
