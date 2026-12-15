package com.nequi.franchises.repository;

import com.nequi.franchises.domain.entity.BranchItem;
import com.nequi.franchises.domain.entity.FranchiseItem;
import com.nequi.franchises.domain.entity.ItemKeys;
import com.nequi.franchises.domain.entity.ItemTypes;
import com.nequi.franchises.domain.entity.ProductItem;
import com.nequi.franchises.domain.error.NotFoundException;
import com.nequi.franchises.domain.error.NotFoundKey;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.DeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.PagePublisher;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.ScanEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.UpdateItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/**
 * DynamoDB adapter of {@link FranchiseRepository}.
 *
 * <p>Single table, one partition per franchise, so a franchise and all of its
 * branches and products are read with a single query. Writes that must not
 * create or resurrect a row are protected with DynamoDB condition expressions,
 * which keeps the API free of read-before-write round trips and race conditions.
 *
 * <p>All calls go through {@link DynamoDbAsyncClient}, therefore no thread is
 * parked while DynamoDB answers and the reactive chain never blocks.
 */
@Repository
public class DynamoDbFranchiseRepository implements FranchiseRepository {

    private static final String PK = "pk";
    private static final String SK = "sk";

    private final DynamoDbAsyncTable<FranchiseItem> franchises;
    private final DynamoDbAsyncTable<BranchItem> branches;
    private final DynamoDbAsyncTable<ProductItem> products;

    public DynamoDbFranchiseRepository(DynamoDbAsyncTable<FranchiseItem> franchises,
                                       DynamoDbAsyncTable<BranchItem> branches,
                                       DynamoDbAsyncTable<ProductItem> products) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
    }

    // ------------------------------------------------------------------ franchise

    @Override
    public Mono<FranchiseItem> insertFranchise(FranchiseItem item) {
        return Mono.fromFuture(franchises.putItem(PutItemEnhancedRequest
                        .builder(FranchiseItem.class)
                        .item(item)
                        .build()))
                .thenReturn(item);
    }

    @Override
    public Mono<FranchiseItem> findFranchise(String franchiseId) {
        return Mono.fromFuture(franchises.getItem(franchiseKey(franchiseId)));
    }

    @Override
    public Flux<FranchiseItem> findAllFranchises() {
        Expression onlyFranchises = Expression.builder()
                .expression("#type = :type")
                .expressionNames(Map.of("#type", "type"))
                .expressionValues(Map.of(":type", AttributeValue.fromS(ItemTypes.FRANCHISE)))
                .build();
        return flatten(franchises.scan(ScanEnhancedRequest.builder()
                .filterExpression(onlyFranchises)
                .build()));
    }

    @Override
    public Mono<FranchiseItem> updateFranchise(FranchiseItem patch) {
        return Mono.fromFuture(franchises.updateItem(UpdateItemEnhancedRequest.builder(FranchiseItem.class)
                        .item(patch)
                        .ignoreNulls(true)
                        .conditionExpression(rowExists())
                        .build()))
                .onErrorMap(ConditionalCheckFailedException.class,
                        e -> new NotFoundException(new NotFoundKey("Franchise", "id", patch.getFranchiseId())));
    }

    @Override
    public Mono<Void> deleteFranchiseCascade(String franchiseId) {
        Key partition = Key.builder().partitionValue(ItemKeys.franchisePk(franchiseId)).build();
        return flatten(franchises.query(QueryEnhancedRequest.builder()
                        .queryConditional(QueryConditional.keyEqualTo(partition))
                        .attributesToProject(PK, SK)
                        .build()))
                .flatMap(row -> Mono.fromFuture(franchises.deleteItem(key(row.getPk(), row.getSk()))))
                .then();
    }

    // --------------------------------------------------------------------- branch

    @Override
    public Mono<BranchItem> insertBranch(BranchItem item) {
        return Mono.fromFuture(branches.putItem(PutItemEnhancedRequest
                        .builder(BranchItem.class)
                        .item(item)
                        .build()))
                .thenReturn(item);
    }

    @Override
    public Mono<BranchItem> findBranch(String franchiseId, String branchId) {
        return Mono.fromFuture(branches.getItem(branchKey(franchiseId, branchId)));
    }

    @Override
    public Flux<BranchItem> findBranches(String franchiseId) {
        return queryBySortKeyPrefix(branches, franchiseId, ItemKeys.BRANCH_PREFIX);
    }

    @Override
    public Mono<BranchItem> updateBranch(BranchItem patch) {
        return Mono.fromFuture(branches.updateItem(UpdateItemEnhancedRequest.builder(BranchItem.class)
                        .item(patch)
                        .ignoreNulls(true)
                        .conditionExpression(rowExists())
                        .build()))
                .onErrorMap(ConditionalCheckFailedException.class,
                        e -> new NotFoundException(new NotFoundKey("Branch", "id", patch.getBranchId())));
    }

    @Override
    public Mono<Void> deleteBranchCascade(String franchiseId, String branchId) {
        return queryBySortKeyPrefix(products, franchiseId, ItemKeys.productSkPrefix(branchId))
                .flatMap(product -> Mono.fromFuture(products.deleteItem(key(product.getPk(), product.getSk()))))
                .then(Mono.fromFuture(branches.deleteItem(branchKey(franchiseId, branchId))))
                .then();
    }

    // -------------------------------------------------------------------- product

    @Override
    public Mono<ProductItem> insertProduct(ProductItem item) {
        return Mono.fromFuture(products.putItem(PutItemEnhancedRequest
                        .builder(ProductItem.class)
                        .item(item)
                        .build()))
                .thenReturn(item);
    }

    @Override
    public Mono<ProductItem> findProduct(String franchiseId, String branchId, String productId) {
        return Mono.fromFuture(products.getItem(productKey(franchiseId, branchId, productId)));
    }

    @Override
    public Flux<ProductItem> findProducts(String franchiseId, String branchId) {
        return queryBySortKeyPrefix(products, franchiseId, ItemKeys.productSkPrefix(branchId));
    }

    @Override
    public Flux<ProductItem> findAllProducts(String franchiseId) {
        return queryBySortKeyPrefix(products, franchiseId, ItemKeys.PRODUCT_PREFIX);
    }

    @Override
    public Mono<ProductItem> updateProduct(ProductItem patch) {
        return Mono.fromFuture(products.updateItem(UpdateItemEnhancedRequest.builder(ProductItem.class)
                        .item(patch)
                        .ignoreNulls(true)
                        .conditionExpression(rowExists())
                        .build()))
                .onErrorMap(ConditionalCheckFailedException.class,
                        e -> new NotFoundException(new NotFoundKey("Product", "id", patch.getProductId())));
    }

    @Override
    public Mono<Void> deleteProduct(String franchiseId, String branchId, String productId) {
        return Mono.fromFuture(products.deleteItem(DeleteItemEnhancedRequest.builder()
                        .key(productKey(franchiseId, branchId, productId))
                        .conditionExpression(rowExists())
                        .build()))
                .onErrorMap(ConditionalCheckFailedException.class,
                        e -> new NotFoundException(new NotFoundKey("Product", "id", productId)))
                .then();
    }

    // -------------------------------------------------------------------- helpers

    /** Query of a partition restricted to the sort keys sharing one literal prefix. */
    private static <T> Flux<T> queryBySortKeyPrefix(DynamoDbAsyncTable<T> table, String franchiseId, String prefix) {
        return flatten(table.query(QueryEnhancedRequest.builder()
                .queryConditional(QueryConditional.sortBeginsWith(
                        Key.builder()
                                .partitionValue(ItemKeys.franchisePk(franchiseId))
                                .sortValue(prefix)
                                .build()))
                .build()));
    }

    /** Turns the page publisher of the enhanced client into a flat stream of items. */
    private static <T> Flux<T> flatten(PagePublisher<T> publisher) {
        return Flux.from(publisher)
                .map(Page::items)
                .flatMapIterable(Function.identity());
    }

    /** Condition that fails a write when the targeted row does not exist. */
    private static Expression rowExists() {
        return Expression.builder()
                .expression("attribute_exists(#sk)")
                .expressionNames(Map.of("#sk", SK))
                .build();
    }

    private static Key key(String pk, String sk) {
        return Key.builder().partitionValue(pk).sortValue(sk).build();
    }

    private static Key franchiseKey(String franchiseId) {
        return key(ItemKeys.franchisePk(franchiseId), ItemKeys.franchiseSk(franchiseId));
    }

    private static Key branchKey(String franchiseId, String branchId) {
        return key(ItemKeys.franchisePk(franchiseId), ItemKeys.branchSk(branchId));
    }

    private static Key productKey(String franchiseId, String branchId, String productId) {
        return key(ItemKeys.franchisePk(franchiseId), ItemKeys.productSk(branchId, productId));
    }
}
