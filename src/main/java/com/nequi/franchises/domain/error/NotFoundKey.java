package com.nequi.franchises.domain.error;

/**
 * Signals that an aggregate member does not exist. Mapped to HTTP 404 by the
 * web layer.
 *
 * @param resource logical resource name, e.g. {@code Franchise}
 * @param attribute attribute used to identify it, e.g. {@code id}
 * @param value     value that was looked up
 */
public record NotFoundKey(String resource, String attribute, String value) {

    public String message() {
        return "%s with %s '%s' was not found".formatted(resource, attribute, value);
    }
}
