package com.nequi.franchises.web;

import com.nequi.franchises.domain.error.ConflictException;
import com.nequi.franchises.domain.error.NotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.web.server.UnsupportedMediaTypeStatusException;
import software.amazon.awssdk.services.dynamodb.model.DynamoDbException;

/**
 * Turns domain and framework exceptions into RFC 7807 problem details, so every
 * failure answers with the same machine readable shape:
 *
 * <pre>
 * {"type":"urn:nequi:error:resource-not-found","title":"Resource not found","status":404,
 *  "detail":"Branch with id 'x' was not found","instance":"/api/v1/franchises/.../branches/x",
 *  "code":"RESOURCE_NOT_FOUND","resource":"Branch","attribute":"id","value":"x"}
 * </pre>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 404 - the franchise, branch or product does not exist. */
    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException ex, ServerWebExchange exchange) {
        ProblemDetail problem = problem(HttpStatus.NOT_FOUND, "resource-not-found",
                "Resource not found", ex.getMessage(), exchange);
        problem.setProperty("code", "RESOURCE_NOT_FOUND");
        problem.setProperty("resource", ex.key().resource());
        problem.setProperty("attribute", ex.key().attribute());
        problem.setProperty("value", ex.key().value());
        return problem;
    }

    /** 409 - the name is already used in the same scope. */
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex, ServerWebExchange exchange) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "duplicate-name",
                "Name already in use", ex.getMessage(), exchange);
        problem.setProperty("code", "DUPLICATE_NAME");
        return problem;
    }

    /** 400 - bean validation failed on the request body. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                      ServerWebExchange exchange) {
        return validationProblem(ex, exchange);
    }

    /** 400 - bean validation failed on the request body (WebFlux binding). */
    @ExceptionHandler(WebExchangeBindException.class)
    public ProblemDetail handleWebExchangeBind(WebExchangeBindException ex, ServerWebExchange exchange) {
        return validationProblem(ex.getBindingResult(), exchange);
    }

    /** 400 - bean validation failed on a path variable or query parameter. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex, ServerWebExchange exchange) {
        List<Map<String, String>> violations = ex.getConstraintViolations().stream()
                .map(GlobalExceptionHandler::describe)
                .toList();
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-failed",
                "Validation failed", "Request parameters are not valid", exchange);
        problem.setProperty("code", "VALIDATION_FAILED");
        problem.setProperty("errors", violations);
        return problem;
    }

    /**
     * 400 - a value the domain refuses reached the service, for instance a blank
     * name that bean validation should have stopped at the DTO. Signalled as an
     * error inside the pipeline, so it still answers 400 instead of falling into
     * the catch-all 500.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex, ServerWebExchange exchange) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-failed", "Validation failed",
                ex.getMessage() == null ? "The request is not valid" : ex.getMessage(), exchange);
        problem.setProperty("code", "VALIDATION_FAILED");
        return problem;
    }

    /** 400 - malformed or unreadable JSON body. */
    @ExceptionHandler(ServerWebInputException.class)
    public ProblemDetail handleServerWebInput(ServerWebInputException ex, ServerWebExchange exchange) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "invalid-body",
                "Malformed request body", "The request body could not be read as JSON", exchange);
        problem.setProperty("code", "INVALID_BODY");
        return problem;
    }

    /** 415 - the request body is not JSON. */
    @ExceptionHandler(UnsupportedMediaTypeStatusException.class)
    public ProblemDetail handleUnsupportedMediaType(UnsupportedMediaTypeStatusException ex,
                                                    ServerWebExchange exchange) {
        ProblemDetail problem = problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported-media-type",
                "Unsupported media type", "Send the body as application/json", exchange);
        problem.setProperty("code", "UNSUPPORTED_MEDIA_TYPE");
        return problem;
    }

    /** 503 - DynamoDB rejected or refused the call. */
    @ExceptionHandler(DynamoDbException.class)
    public ProblemDetail handleDynamoDb(DynamoDbException ex, ServerWebExchange exchange) {
        log.error("DynamoDB failure on {}", exchange.getRequest().getPath(), ex);
        ProblemDetail problem = problem(HttpStatus.SERVICE_UNAVAILABLE, "persistence-unavailable",
                "Persistence unavailable", "The catalogue store could not process the request", exchange);
        problem.setProperty("code", "PERSISTENCE_UNAVAILABLE");
        return problem;
    }

    /** 500 - anything unexpected; the identifier in the response ties it to a log line. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, ServerWebExchange exchange) {
        log.error("Unhandled failure on {}", exchange.getRequest().getPath(), ex);
        ProblemDetail problem = problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error",
                "Internal server error", "The request could not be completed", exchange);
        problem.setProperty("code", "INTERNAL_ERROR");
        return problem;
    }

    // -------------------------------------------------------------------- helpers

    private ProblemDetail validationProblem(BindingResult binding, ServerWebExchange exchange) {
        List<Map<String, String>> errors = binding.getFieldErrors().stream()
                .map(GlobalExceptionHandler::describe)
                .toList();
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-failed",
                "Validation failed", "One or more fields are not valid", exchange);
        problem.setProperty("code", "VALIDATION_FAILED");
        problem.setProperty("errors", errors);
        return problem;
    }

    private static Map<String, String> describe(FieldError error) {
        return Map.of(
                "field", error.getField(),
                "message", error.getDefaultMessage() == null ? "invalid value" : error.getDefaultMessage(),
                "rejected", String.valueOf(error.getRejectedValue()));
    }

    private static Map<String, String> describe(ConstraintViolation<?> violation) {
        return Map.of(
                "field", String.valueOf(violation.getPropertyPath()),
                "message", violation.getMessage(),
                "rejected", String.valueOf(violation.getInvalidValue()));
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title,
                                         String detail, ServerWebExchange exchange) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:nequi:error:" + type));
        problem.setTitle(title);
        problem.setInstance(exchange.getRequest().getURI());
        return problem;
    }
}
