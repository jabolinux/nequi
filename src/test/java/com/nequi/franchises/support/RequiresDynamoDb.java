package com.nequi.franchises.support;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a test that needs a live DynamoDB engine. The test is skipped, with an
 * explanatory message, when no endpoint answers - typically on a machine where
 * Floci was not started.
 *
 * <pre>
 * docker compose -f infra/floci/compose.yaml up -d     # Floci on localhost:4566
 * TEST_DYNAMODB_ENDPOINT=http://localhost:8000 mvn verify
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(RequiresDynamoDb.DynamoDbReachable.class)
public @interface RequiresDynamoDb {

    /** Disables the test when the resolved endpoint is not reachable. */
    class DynamoDbReachable implements ExecutionCondition {

        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            String endpoint = DynamoDbEndpoint.resolve();
            return DynamoDbEndpoint.isReachable(endpoint)
                    ? ConditionEvaluationResult.enabled("DynamoDB endpoint " + endpoint + " is reachable")
                    : ConditionEvaluationResult.disabled(
                            "No DynamoDB endpoint at " + endpoint
                                    + ". Start Floci (docker compose -f infra/floci/compose.yaml up -d)"
                                    + " or point TEST_DYNAMODB_ENDPOINT to one.");
        }
    }
}
