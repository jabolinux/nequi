package com.nequi.franchises.domain.error;

/** Raised when a write would break a uniqueness rule. Mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
