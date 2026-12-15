package com.nequi.franchises.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/franchises}. */
public record CreateFranchiseRequest(
        @NotBlank @Size(max = 120) String name) {
}
