package com.nequi.franchises.support;

import java.net.URI;

/**
 * Where the integration tests look for a DynamoDB engine.
 *
 * <p>Resolution order: {@code -Dtest.dynamodb.endpoint}, then the environment
 * variable {@code TEST_DYNAMODB_ENDPOINT}, then Floci at its default port. Any
 * DynamoDB-compatible endpoint works (Floci, LocalStack, DynamoDB Local).
 */
public final class DynamoDbEndpoint {

    public static final String DEFAULT_ENDPOINT = "http://localhost:4566";

    private DynamoDbEndpoint() {
    }

    public static String resolve() {
        String fromProperty = System.getProperty("test.dynamodb.endpoint");
        if (isSet(fromProperty)) {
            return fromProperty;
        }
        String fromEnvironment = System.getenv("TEST_DYNAMODB_ENDPOINT");
        return isSet(fromEnvironment) ? fromEnvironment : DEFAULT_ENDPOINT;
    }

    /** True when something answers TCP on the host and port of the endpoint. */
    public static boolean isReachable() {
        return isReachable(resolve());
    }

    public static boolean isReachable(String endpoint) {
        URI uri = URI.create(endpoint);
        int port = uri.getPort() == -1 ? ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80) : uri.getPort();
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(uri.getHost(), port), 500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank();
    }
}
