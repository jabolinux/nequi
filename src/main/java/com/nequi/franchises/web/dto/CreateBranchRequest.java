package com.nequi.franchises.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/franchises/{franchiseId}/branches}. */
public record CreateBranchRequest(
        @NotBlank @Size(max = 120) String name) {
}
