package com.nequi.franchises.domain.view;

import java.time.Instant;

/** Product offered by a branch, with the stock available in that branch. */
public record ProductView(String id,
                          String franchiseId,
                          String branchId,
                          String name,
                          long stock,
                          Instant createdAt,
                          Instant updatedAt) {
}
