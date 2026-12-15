package com.nequi.franchises.service;

import com.nequi.franchises.domain.entity.BranchItem;
import com.nequi.franchises.domain.entity.FranchiseItem;
import com.nequi.franchises.domain.entity.ProductItem;
import com.nequi.franchises.domain.error.ConflictException;
import com.nequi.franchises.domain.error.NotFoundException;
import com.nequi.franchises.domain.error.NotFoundKey;
import com.nequi.franchises.domain.view.BranchView;
import com.nequi.franchises.domain.view.FranchiseDetailView;
import com.nequi.franchises.domain.view.FranchiseDetailView.BranchWithProductsView;
import com.nequi.franchises.domain.view.FranchiseView;
import com.nequi.franchises.domain.view.ProductView;
import com.nequi.franchises.domain.view.TopStockProductView;
import com.nequi.franchises.repository.FranchiseRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Business rules of the catalogue: uniqueness of names inside each scope,
 * existence checks and the "product with the most stock per branch" report.
 *
 * <p>Written as a lazy reactive pipeline: every step is assembled inside
 * {@code Mono.defer}, so a failing guard short circuits before the next read or
 * write is even created, and the report is produced with {@code groupBy} plus
 * {@code reduce} instead of mutable accumulators.
 */
@Service
public class FranchiseService {

    /** Highest stock wins; ties are broken by name so the report is deterministic. */
    private static final Comparator<ProductItem> BEST_STOCK_FIRST =
            Comparator.comparingLong(ProductItem::getStock).reversed()
                    .thenComparing(ProductItem::getName, String.CASE_INSENSITIVE_ORDER);

    private static final Comparator<String> BY_NAME = String.CASE_INSENSITIVE_ORDER;

    private final FranchiseRepository repository;
    private final Clock clock;

    public FranchiseService(FranchiseRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ franchise

    /** Creates a franchise, rejecting a name that another franchise already uses. */
    public Mono<FranchiseView> createFranchise(String name) {
        return Mono.defer(() -> {
            String clean = requireName(name);
            return noFranchiseNamed(clean)
                    .then(Mono.defer(() -> repository.insertFranchise(
                            FranchiseItem.of(newId(), clean, now()))))
                    .map(FranchiseService::toView);
        });
    }

    public Flux<FranchiseView> listFranchises() {
        return Flux.defer(() -> repository.findAllFranchises())
                .map(FranchiseService::toView)
                .sort(Comparator.comparing(FranchiseView::name, BY_NAME));
    }

    /** Franchise with its branches and, per branch, its products. */
    public Mono<FranchiseDetailView> findFranchise(String franchiseId) {
        return requireFranchise(franchiseId)
                .then(Mono.defer(() -> Mono.zip(findFranchiseView(franchiseId),
                        findBranchesWithProducts(franchiseId))))
                .map(joined -> new FranchiseDetailView(joined.getT1(), joined.getT2()));
    }

    /** Renames a franchise; the conditional write answers 404 when it is gone. */
    public Mono<FranchiseView> renameFranchise(String franchiseId, String name) {
        return Mono.defer(() -> {
            String clean = requireName(name);
            return noFranchiseNamed(clean)
                    .then(Mono.defer(() -> {
                        FranchiseItem patch = FranchiseItem.patch(franchiseId);
                        patch.setName(clean);
                        patch.setUpdatedAt(now());
                        return repository.updateFranchise(patch);
                    }))
                    .map(FranchiseService::toView);
        });
    }

    public Mono<Void> deleteFranchise(String franchiseId) {
        return requireFranchise(franchiseId)
                .then(Mono.defer(() -> repository.deleteFranchiseCascade(franchiseId)));
    }

    // --------------------------------------------------------------------- branch

    /** Adds a branch to a franchise, keeping branch names unique inside it. */
    public Mono<BranchView> addBranch(String franchiseId, String name) {
        return Mono.defer(() -> {
            String clean = requireName(name);
            return requireFranchise(franchiseId)
                    .then(Mono.defer(() -> noBranchNamed(franchiseId, clean)))
                    .then(Mono.defer(() -> repository.insertBranch(
                            BranchItem.of(franchiseId, newId(), clean, now()))))
                    .map(FranchiseService::toView);
        });
    }

    public Flux<BranchView> listBranches(String franchiseId) {
        return requireFranchise(franchiseId)
                .thenMany(Flux.defer(() -> repository.findBranches(franchiseId).map(FranchiseService::toView)))
                .sort(Comparator.comparing(BranchView::name, BY_NAME));
    }

    public Mono<BranchView> renameBranch(String franchiseId, String branchId, String name) {
        return Mono.defer(() -> {
            String clean = requireName(name);
            return requireFranchise(franchiseId)
                    .then(Mono.defer(() -> noOtherBranchNamed(franchiseId, branchId, clean)))
                    .then(Mono.defer(() -> {
                        BranchItem patch = BranchItem.patch(franchiseId, branchId);
                        patch.setName(clean);
                        patch.setUpdatedAt(now());
                        return repository.updateBranch(patch);
                    }))
                    .map(FranchiseService::toView);
        });
    }

    public Mono<Void> deleteBranch(String franchiseId, String branchId) {
        return requireFranchise(franchiseId)
                .then(requireBranch(franchiseId, branchId))
                .then(Mono.defer(() -> repository.deleteBranchCascade(franchiseId, branchId)));
    }

    // -------------------------------------------------------------------- product

    /** Adds a product to a branch, keeping product names unique inside the branch. */
    public Mono<ProductView> addProduct(String franchiseId, String branchId, String name, long stock) {
        return Mono.defer(() -> {
            String clean = requireName(name);
            return requireFranchise(franchiseId)
                    .then(requireBranch(franchiseId, branchId))
                    .then(Mono.defer(() -> noProductNamed(franchiseId, branchId, clean)))
                    .then(Mono.defer(() -> repository.insertProduct(
                            ProductItem.of(franchiseId, branchId, newId(), clean, stock, now()))))
                    .map(FranchiseService::toView);
        });
    }

    public Flux<ProductView> listProducts(String franchiseId, String branchId) {
        return requireFranchise(franchiseId)
                .then(requireBranch(franchiseId, branchId))
                .thenMany(Flux.defer(() ->
                        repository.findProducts(franchiseId, branchId).map(FranchiseService::toView)))
                .sort(Comparator.comparing(ProductView::name, BY_NAME));
    }

    /** Replaces the stock of a product. */
    public Mono<ProductView> updateStock(String franchiseId, String branchId, String productId, long stock) {
        return requireFranchise(franchiseId)
                .then(requireBranch(franchiseId, branchId))
                .then(Mono.defer(() -> {
                    ProductItem patch = ProductItem.patch(franchiseId, branchId, productId);
                    patch.setStock(stock);
                    patch.setUpdatedAt(now());
                    return repository.updateProduct(patch);
                }))
                .map(FranchiseService::toView);
    }

    public Mono<ProductView> renameProduct(String franchiseId, String branchId, String productId, String name) {
        return Mono.defer(() -> {
            String clean = requireName(name);
            return requireFranchise(franchiseId)
                    .then(requireBranch(franchiseId, branchId))
                    .then(Mono.defer(() -> noOtherProductNamed(franchiseId, branchId, productId, clean)))
                    .then(Mono.defer(() -> {
                        ProductItem patch = ProductItem.patch(franchiseId, branchId, productId);
                        patch.setName(clean);
                        patch.setUpdatedAt(now());
                        return repository.updateProduct(patch);
                    }))
                    .map(FranchiseService::toView);
        });
    }

    public Mono<Void> deleteProduct(String franchiseId, String branchId, String productId) {
        return requireFranchise(franchiseId)
                .then(requireBranch(franchiseId, branchId))
                .then(Mono.defer(() -> repository.deleteProduct(franchiseId, branchId, productId)));
    }

    // --------------------------------------------------------------------- report

    /**
     * Product with the most stock of every branch of a franchise. Branches with no
     * products are not part of the report; the result is ordered by branch name.
     */
    public Flux<TopStockProductView> findTopStockPerBranch(String franchiseId) {
        return requireFranchise(franchiseId)
                .then(Mono.defer(() -> repository.findBranches(franchiseId)
                        .collectMap(BranchItem::getBranchId, BranchItem::getName)))
                .flatMapMany(names -> repository.findAllProducts(franchiseId)
                        .groupBy(ProductItem::getBranchId)
                        .flatMap(byBranch -> byBranch
                                .reduce((best, candidate) ->
                                        BEST_STOCK_FIRST.compare(best, candidate) <= 0 ? best : candidate)
                                .map(best -> toTopView(best, names.getOrDefault(byBranch.key(), ""))))
                        .sort(Comparator.comparing(TopStockProductView::branchName, BY_NAME)));
    }

    // -------------------------------------------------------------------- guards

    private Mono<Void> requireFranchise(String franchiseId) {
        return Mono.defer(() -> repository.findFranchise(franchiseId))
                .switchIfEmpty(Mono.error(new NotFoundException(new NotFoundKey("Franchise", "id", franchiseId))))
                .then();
    }

    private Mono<Void> requireBranch(String franchiseId, String branchId) {
        return Mono.defer(() -> repository.findBranch(franchiseId, branchId))
                .switchIfEmpty(Mono.error(new NotFoundException(new NotFoundKey("Branch", "id", branchId))))
                .then();
    }

    private Mono<Void> noFranchiseNamed(String name) {
        return repository.findAllFranchises()
                .filter(franchise -> equalsIgnoreCase(franchise.getName(), name))
                .hasElements()
                .flatMap(taken -> conflictIf(taken, "Franchise", name));
    }

    private Mono<Void> noBranchNamed(String franchiseId, String name) {
        return repository.findBranches(franchiseId)
                .filter(branch -> equalsIgnoreCase(branch.getName(), name))
                .hasElements()
                .flatMap(taken -> conflictIf(taken, "Branch", name));
    }

    /** Same as {@link #noBranchNamed} but ignoring the branch being renamed. */
    private Mono<Void> noOtherBranchNamed(String franchiseId, String branchId, String name) {
        return repository.findBranches(franchiseId)
                .filter(branch -> !branch.getBranchId().equals(branchId))
                .filter(branch -> equalsIgnoreCase(branch.getName(), name))
                .hasElements()
                .flatMap(taken -> conflictIf(taken, "Branch", name));
    }

    private Mono<Void> noProductNamed(String franchiseId, String branchId, String name) {
        return repository.findProducts(franchiseId, branchId)
                .filter(product -> equalsIgnoreCase(product.getName(), name))
                .hasElements()
                .flatMap(taken -> conflictIf(taken, "Product", name));
    }

    /** Same as {@link #noProductNamed} but ignoring the product being renamed. */
    private Mono<Void> noOtherProductNamed(String franchiseId, String branchId, String productId, String name) {
        return repository.findProducts(franchiseId, branchId)
                .filter(product -> !product.getProductId().equals(productId))
                .filter(product -> equalsIgnoreCase(product.getName(), name))
                .hasElements()
                .flatMap(taken -> conflictIf(taken, "Product", name));
    }

    private static Mono<Void> conflictIf(boolean taken, String resource, String name) {
        return taken
                ? Mono.error(new ConflictException("%s named '%s' already exists".formatted(resource, name)))
                : Mono.empty();
    }

    // -------------------------------------------------------------------- mapping

    private Mono<FranchiseView> findFranchiseView(String franchiseId) {
        return repository.findFranchise(franchiseId).map(FranchiseService::toView);
    }

    private Mono<List<BranchWithProductsView>> findBranchesWithProducts(String franchiseId) {
        return repository.findBranches(franchiseId)
                .flatMap(branch -> repository.findProducts(franchiseId, branch.getBranchId())
                        .map(FranchiseService::toView)
                        .collectList()
                        .map(products -> new BranchWithProductsView(toView(branch), products)))
                .collectList()
                .map(branches -> branches.stream()
                        .sorted(Comparator.comparing(view -> view.branch().name(), BY_NAME))
                        .toList());
    }

    private String now() {
        return Instant.now(clock).toString();
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        return name.strip();
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        return left != null && left.equalsIgnoreCase(right);
    }

    private static FranchiseView toView(FranchiseItem item) {
        return new FranchiseView(item.getFranchiseId(), item.getName(),
                parse(item.getCreatedAt()), parse(item.getUpdatedAt()));
    }

    private static BranchView toView(BranchItem item) {
        return new BranchView(item.getBranchId(), item.getFranchiseId(), item.getName(),
                parse(item.getCreatedAt()), parse(item.getUpdatedAt()));
    }

    private static ProductView toView(ProductItem item) {
        return new ProductView(item.getProductId(), item.getFranchiseId(), item.getBranchId(),
                item.getName(), item.getStock() == null ? 0L : item.getStock(),
                parse(item.getCreatedAt()), parse(item.getUpdatedAt()));
    }

    private static TopStockProductView toTopView(ProductItem best, String branchName) {
        return new TopStockProductView(best.getBranchId(), branchName, best.getProductId(),
                best.getName(), best.getStock() == null ? 0L : best.getStock());
    }

    private static Instant parse(String timestamp) {
        return timestamp == null || timestamp.isBlank() ? null : Instant.parse(timestamp);
    }
}
