package com.nequi.franchises.domain.view;

import java.time.Instant;

/** Branch of a franchise. */
public record BranchView(String id,
                         String franchiseId,
                         String name,
                         Instant createdAt,
                         Instant updatedAt) {
}
