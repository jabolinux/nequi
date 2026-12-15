package com.nequi.franchises.domain.view;

import java.time.Instant;

/** Franchise as the API exposes it: identifier, name and audit timestamps. */
public record FranchiseView(String id, String name, Instant createdAt, Instant updatedAt) {
}
