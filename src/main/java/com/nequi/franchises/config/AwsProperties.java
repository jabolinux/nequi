package com.nequi.franchises.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings for the DynamoDB table that stores the catalogue.
 *
 * <p>{@code endpoint} is what makes the same binary work against the local
 * emulator (Floci / DynamoDB Local) and against real AWS: when it is blank the
 * SDK resolves the regional AWS endpoint and the credentials chain is the
 * default one (instance profile, OIDC, ~/.aws/credentials, ...).
 *
 * @param region              AWS region, e.g. {@code us-east-1}
 * @param endpoint            custom endpoint URI, e.g. {@code http://localhost:4566}; blank means real AWS
 * @param accessKey           static access key id; used only together with {@code secretKey}
 * @param secretKey           static secret access key
 * @param table               table name, e.g. {@code nequi-franchises}
 * @param createTableIfMissing when true the table is created on startup if absent (dev/demo);
 *                             keep it false where Terraform owns the table
 */
@ConfigurationProperties(prefix = "nequi.aws")
public record AwsProperties(
        String region,
        String endpoint,
        String accessKey,
        String secretKey,
        String table,
        boolean createTableIfMissing) {

    /** True when the client must be pointed to an emulator instead of AWS. */
    public boolean customEndpoint() {
        return endpoint != null && !endpoint.isBlank();
    }

    /** True when static credentials were supplied instead of the default chain. */
    public boolean staticCredentials() {
        return accessKey != null && !accessKey.isBlank()
                && secretKey != null && !secretKey.isBlank();
    }
}
