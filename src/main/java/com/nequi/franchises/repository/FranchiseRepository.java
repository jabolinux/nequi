package com.nequi.franchises.repository;

import com.nequi.franchises.domain.entity.BranchItem;
import com.nequi.franchises.domain.entity.FranchiseItem;
import com.nequi.franchises.domain.entity.ProductItem;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Persistence port for the franchise aggregate.
 *
 * <p>Everything is reactive: implementations must never block a Netty event
 * loop. Mutating operations that target a single row are expected to fail with
 * {@link com.nequi.franchises.domain.error.NotFoundException} when the row is
 * absent, so the service does not need a read-before-write round trip.
 */
public interface FranchiseRepository {

    Mono<FranchiseItem> insertFranchise(FranchiseItem item);

    Mono<FranchiseItem> findFranchise(String franchiseId);

    Flux<FranchiseItem> findAllFranchises();

    /** Removes the franchise row and every branch and product that hangs from it. */
    Mono<Void> deleteFranchiseCascade(String franchiseId);

    Mono<BranchItem> insertBranch(BranchItem item);

    Mono<BranchItem> findBranch(String franchiseId, String branchId);

    Flux<BranchItem> findBranches(String franchiseId);

    /** Removes one branch together with all of its products. */
    Mono<Void> deleteBranchCascade(String franchiseId, String branchId);

    Mono<ProductItem> insertProduct(ProductItem item);

    Mono<ProductItem> findProduct(String franchiseId, String branchId, String productId);

    Flux<ProductItem> findProducts(String franchiseId, String branchId);

    /** Every product of a franchise, regardless of branch, in a single query. */
    Flux<ProductItem> findAllProducts(String franchiseId);

    /**
     * Applies a partial update (only the attributes set in {@code patch} are written)
     * guarded by a DynamoDB condition on the key, and returns the stored row.
     */
    Mono<ProductItem> updateProduct(ProductItem patch);

    /** Renames a branch in place, guarded by a condition on the key. */
    Mono<BranchItem> updateBranch(BranchItem patch);

    /** Renames a franchise in place, guarded by a condition on the key. */
    Mono<FranchiseItem> updateFranchise(FranchiseItem patch);

    /** Deletes a product, failing with {@code NotFoundException} when it is not there. */
    Mono<Void> deleteProduct(String franchiseId, String branchId, String productId);
}
