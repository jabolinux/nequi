package com.nequi.franchises.web;

import com.nequi.franchises.domain.view.BranchView;
import com.nequi.franchises.domain.view.FranchiseDetailView;
import com.nequi.franchises.domain.view.FranchiseView;
import com.nequi.franchises.domain.view.ProductView;
import com.nequi.franchises.domain.view.TopStockProductView;
import com.nequi.franchises.service.FranchiseService;
import com.nequi.franchises.web.dto.CreateBranchRequest;
import com.nequi.franchises.web.dto.CreateFranchiseRequest;
import com.nequi.franchises.web.dto.CreateProductRequest;
import com.nequi.franchises.web.dto.RenameRequest;
import com.nequi.franchises.web.dto.UpdateStockRequest;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * HTTP surface of the catalogue.
 *
 * <p>Every handler returns a {@link Mono} or a {@link Flux}: the request thread
 * (a Netty event loop) is released as soon as the call is issued.
 */
@RestController
@RequestMapping(path = FranchiseController.BASE_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
public class FranchiseController {

    static final String BASE_PATH = "/api/v1/franchises";

    private final FranchiseService service;

    public FranchiseController(FranchiseService service) {
        this.service = service;
    }

    // ------------------------------------------------------------------ franchise

    /** Criterion 2: add a new franchise. */
    @PostMapping
    public Mono<ResponseEntity<FranchiseView>> createFranchise(@Valid @RequestBody CreateFranchiseRequest request) {
        return service.createFranchise(request.name())
                .map(view -> ResponseEntity.created(URI.create(BASE_PATH + "/" + view.id())).body(view));
    }

    @GetMapping
    public Flux<FranchiseView> listFranchises() {
        return service.listFranchises();
    }

    /** Franchise with its branches and products, handy to verify the whole aggregate. */
    @GetMapping("/{franchiseId}")
    public Mono<FranchiseDetailView> getFranchise(@PathVariable String franchiseId) {
        return service.findFranchise(franchiseId);
    }

    /** Extra: rename a franchise. */
    @PutMapping("/{franchiseId}")
    public Mono<FranchiseView> renameFranchise(@PathVariable String franchiseId,
                                               @Valid @RequestBody RenameRequest request) {
        return service.renameFranchise(franchiseId, request.name());
    }

    @DeleteMapping("/{franchiseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteFranchise(@PathVariable String franchiseId) {
        return service.deleteFranchise(franchiseId);
    }

    // --------------------------------------------------------------------- branch

    /** Criterion 3: add a new branch to a franchise. */
    @PostMapping("/{franchiseId}/branches")
    public Mono<ResponseEntity<BranchView>> addBranch(@PathVariable String franchiseId,
                                                      @Valid @RequestBody CreateBranchRequest request) {
        return service.addBranch(franchiseId, request.name())
                .map(view -> ResponseEntity.created(
                        URI.create(BASE_PATH + "/" + franchiseId + "/branches/" + view.id())).body(view));
    }

    @GetMapping("/{franchiseId}/branches")
    public Flux<BranchView> listBranches(@PathVariable String franchiseId) {
        return service.listBranches(franchiseId);
    }

    /** Extra: rename a branch. */
    @PutMapping("/{franchiseId}/branches/{branchId}")
    public Mono<BranchView> renameBranch(@PathVariable String franchiseId,
                                         @PathVariable String branchId,
                                         @Valid @RequestBody RenameRequest request) {
        return service.renameBranch(franchiseId, branchId, request.name());
    }

    @DeleteMapping("/{franchiseId}/branches/{branchId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteBranch(@PathVariable String franchiseId, @PathVariable String branchId) {
        return service.deleteBranch(franchiseId, branchId);
    }

    // -------------------------------------------------------------------- product

    /** Criterion 4: add a new product to a branch. */
    @PostMapping("/{franchiseId}/branches/{branchId}/products")
    public Mono<ResponseEntity<ProductView>> addProduct(@PathVariable String franchiseId,
                                                        @PathVariable String branchId,
                                                        @Valid @RequestBody CreateProductRequest request) {
        return service.addProduct(franchiseId, branchId, request.name(), request.stock())
                .map(view -> ResponseEntity.created(URI.create(BASE_PATH + "/" + franchiseId
                        + "/branches/" + branchId + "/products/" + view.id())).body(view));
    }

    @GetMapping("/{franchiseId}/branches/{branchId}/products")
    public Flux<ProductView> listProducts(@PathVariable String franchiseId, @PathVariable String branchId) {
        return service.listProducts(franchiseId, branchId);
    }

    /** Criterion 5: remove a product from a branch. */
    @DeleteMapping("/{franchiseId}/branches/{branchId}/products/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteProduct(@PathVariable String franchiseId,
                                    @PathVariable String branchId,
                                    @PathVariable String productId) {
        return service.deleteProduct(franchiseId, branchId, productId);
    }

    /** Criterion 6: change the stock of a product. */
    @PutMapping("/{franchiseId}/branches/{branchId}/products/{productId}/stock")
    public Mono<ProductView> updateStock(@PathVariable String franchiseId,
                                         @PathVariable String branchId,
                                         @PathVariable String productId,
                                         @Valid @RequestBody UpdateStockRequest request) {
        return service.updateStock(franchiseId, branchId, productId, request.stock());
    }

    /** Extra: rename a product. */
    @PutMapping("/{franchiseId}/branches/{branchId}/products/{productId}")
    public Mono<ProductView> renameProduct(@PathVariable String franchiseId,
                                           @PathVariable String branchId,
                                           @PathVariable String productId,
                                           @Valid @RequestBody RenameRequest request) {
        return service.renameProduct(franchiseId, branchId, productId, request.name());
    }

    // --------------------------------------------------------------------- report

    /**
     * Criterion 7: for one franchise, the product with the most stock of each
     * branch, every entry tagged with the branch it belongs to.
     */
    @GetMapping("/{franchiseId}/top-stock-per-branch")
    public Flux<TopStockProductView> topStockPerBranch(@PathVariable String franchiseId) {
        return service.findTopStockPerBranch(franchiseId);
    }
}
