package com.nequi.franchises.config;

import java.net.URI;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClientBuilder;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;
import com.nequi.franchises.domain.entity.BranchItem;
import com.nequi.franchises.domain.entity.FranchiseItem;
import com.nequi.franchises.domain.entity.ProductItem;

/**
 * Wires the DynamoDB clients and the three table views (franchise, branch,
 * product) that share one physical table.
 *
 * <p>The same configuration serves the local emulator and AWS: {@code endpoint}
 * decides whether the SDK talks to Floci/DynamoDB Local or to the regional AWS
 * endpoint, and static credentials are only used when they are supplied.
 */
@Configuration(proxyBeanMethods = false)
public class DynamoDbConfig {

    private static final Logger log = LoggerFactory.getLogger(DynamoDbConfig.class);

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public DynamoDbAsyncClient dynamoDbAsyncClient(AwsProperties properties) {
        DynamoDbAsyncClientBuilder builder = DynamoDbAsyncClient.builder()
                .region(region(properties))
                .credentialsProvider(credentials(properties));
        if (properties.customEndpoint()) {
            builder.endpointOverride(URI.create(properties.endpoint()));
        }
        log.info("DynamoDB async client -> table '{}' at {}", properties.table(),
                properties.customEndpoint() ? properties.endpoint() : "aws:" + properties.region());
        return builder.build();
    }

    @Bean
    public DynamoDbEnhancedAsyncClient dynamoDbEnhancedAsyncClient(DynamoDbAsyncClient client) {
        return DynamoDbEnhancedAsyncClient.builder().dynamoDbClient(client).build();
    }

    @Bean
    public DynamoDbAsyncTable<FranchiseItem> franchiseTable(DynamoDbEnhancedAsyncClient client,
                                                            AwsProperties properties) {
        return client.table(properties.table(), TableSchema.fromBean(FranchiseItem.class));
    }

    @Bean
    public DynamoDbAsyncTable<BranchItem> branchTable(DynamoDbEnhancedAsyncClient client,
                                                      AwsProperties properties) {
        return client.table(properties.table(), TableSchema.fromBean(BranchItem.class));
    }

    @Bean
    public DynamoDbAsyncTable<ProductItem> productTable(DynamoDbEnhancedAsyncClient client,
                                                        AwsProperties properties) {
        return client.table(properties.table(), TableSchema.fromBean(ProductItem.class));
    }

    /** Synchronous client, used only for table provisioning at startup. */
    @Bean
    public DynamoDbClient dynamoDbClient(AwsProperties properties) {
        DynamoDbClientBuilder builder = DynamoDbClient.builder()
                .region(region(properties))
                .credentialsProvider(credentials(properties))
                .httpClientBuilder(UrlConnectionHttpClient.builder());
        if (properties.customEndpoint()) {
            builder.endpointOverride(URI.create(properties.endpoint()));
        }
        return builder.build();
    }

    private static Region region(AwsProperties properties) {
        return Region.of(properties.region());
    }

    private static AwsCredentialsProvider credentials(AwsProperties properties) {
        if (properties.staticCredentials()) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        }
        return DefaultCredentialsProvider.builder().build();
    }
}
