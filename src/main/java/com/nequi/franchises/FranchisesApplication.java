package com.nequi.franchises;

import com.nequi.franchises.config.AwsProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point of the reactive Franchises API.
 *
 * <p>Domain: a franchise holds branches, a branch holds products with stock.
 * Persistence is DynamoDB (single-table design) accessed through the async
 * enhanced client, so the whole request path stays non blocking.
 */
@SpringBootApplication
@EnableConfigurationProperties(AwsProperties.class)
public class FranchisesApplication {

    public static void main(String[] args) {
        SpringApplication.run(FranchisesApplication.class, args);
    }
}
