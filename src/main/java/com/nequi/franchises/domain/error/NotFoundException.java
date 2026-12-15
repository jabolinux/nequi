package com.nequi.franchises.domain.error;

/** Raised when an aggregate member does not exist. Mapped to HTTP 404. */
public class NotFoundException extends RuntimeException {

    private final transient NotFoundKey key;

    public NotFoundException(NotFoundKey key) {
        super(key.message());
        this.key = key;
    }

    public NotFoundKey key() {
        return key;
    }
}
