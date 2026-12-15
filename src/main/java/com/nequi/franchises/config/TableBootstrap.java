package com.nequi.franchises.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

/**
 * Creates the single table when it is missing, so the stack runs out of the box
 * against an empty emulator.
 *
 * <p>Runs during bean initialisation, i.e. before the WebFlux server starts
 * accepting requests. In AWS the table is owned by Terraform
 * ({@code infra/terraform/aws}), where {@code CREATE_TABLE_IF_MISSING=false}.
 */
@Component
public class TableBootstrap implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(TableBootstrap.class);

    private final DynamoDbClient client;
    private final AwsProperties properties;

    public TableBootstrap(DynamoDbClient client, AwsProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        if (!properties.createTableIfMissing()) {
            log.info("Table bootstrap disabled, expecting table '{}' to exist", properties.table());
            return;
        }
        String table = properties.table();
        try {
            client.createTable(CreateTableRequest.builder()
                    .tableName(table)
                    .attributeDefinitions(
                            AttributeDefinition.builder().attributeName("pk").attributeType(ScalarAttributeType.S).build(),
                            AttributeDefinition.builder().attributeName("sk").attributeType(ScalarAttributeType.S).build())
                    .keySchema(
                            KeySchemaElement.builder().attributeName("pk").keyType(KeyType.HASH).build(),
                            KeySchemaElement.builder().attributeName("sk").keyType(KeyType.RANGE).build())
                    .billingMode(BillingMode.PAY_PER_REQUEST)
                    .build());
            client.waiter().waitUntilTableExists(b -> b.tableName(table));
            log.info("DynamoDB table '{}' created", table);
        } catch (ResourceInUseException e) {
            log.info("DynamoDB table '{}' already exists", table);
        }
    }
}
