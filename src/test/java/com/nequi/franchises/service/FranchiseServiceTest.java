package com.nequi.franchises.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nequi.franchises.domain.entity.BranchItem;
import com.nequi.franchises.domain.entity.FranchiseItem;
import com.nequi.franchises.domain.entity.ProductItem;
import com.nequi.franchises.domain.error.ConflictException;
import com.nequi.franchises.domain.error.NotFoundException;
import com.nequi.franchises.domain.error.NotFoundKey;
import com.nequi.franchises.domain.view.FranchiseView;
import com.nequi.franchises.domain.view.ProductView;
import com.nequi.franchises.domain.view.TopStockProductView;
import com.nequi.franchises.repository.FranchiseRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class FranchiseServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final String FRANCHISE_ID = "f-1";
    private static final String BRANCH_ID = "b-1";
    private static final String PRODUCT_ID = "p-1";

    @Mock
    private FranchiseRepository repository;

    private FranchiseService service;

    @BeforeEach
    void setUp() {
        service = new FranchiseService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("createFranchise stores a generated id and the audit timestamps")
    void createsFranchise() {
        when(repository.findAllFranchises()).thenReturn(Flux.empty());
        when(repository.insertFranchise(any(FranchiseItem.class)))
                .thenAnswer(call -> Mono.just(call.getArgument(0)));

        StepVerifier.create(service.createFranchise("  Nequi Medellin  "))
                .assertNext(view -> {
                    assertThat(view.id()).isNotBlank();
                    assertThat(view.name()).isEqualTo("Nequi Medellin");
                    assertThat(view.createdAt()).isEqualTo(NOW);
                    assertThat(view.updatedAt()).isEqualTo(NOW);
                })
                .verifyComplete();

        ArgumentCaptor<FranchiseItem> saved = ArgumentCaptor.forClass(FranchiseItem.class);
        verify(repository).insertFranchise(saved.capture());
        assertThat(saved.getValue().getPk()).isEqualTo("FRANCHISE#" + saved.getValue().getFranchiseId());
        assertThat(saved.getValue().getSk()).isEqualTo("FRANCHISE#" + saved.getValue().getFranchiseId());
    }

    @Test
    @DisplayName("createFranchise rejects a name already used by another franchise")
    void rejectsDuplicatedFranchiseName() {
        when(repository.findAllFranchises()).thenReturn(Flux.just(franchise(FRANCHISE_ID, "Nequi Medellin")));

        StepVerifier.create(service.createFranchise("nequi medellin"))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e)
                                .hasMessageStartingWith("Franchise named")
                                .hasMessageContaining("already exists")))
                .verify();

        verify(repository, never()).insertFranchise(any());
    }

    @Test
    @DisplayName("addBranch fails with 404 semantics when the franchise is unknown")
    void addBranchRequiresFranchise() {
        when(repository.findFranchise("missing")).thenReturn(Mono.empty());

        StepVerifier.create(service.addBranch("missing", "Centro"))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOfSatisfying(NotFoundException.class,
                                e -> assertThat(e.key().resource()).isEqualTo("Franchise")))
                .verify();

        verify(repository, never()).insertBranch(any());
    }

    @Test
    @DisplayName("addBranch stores the branch under the franchise partition")
    void addBranchStoresItem() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranches(FRANCHISE_ID)).thenReturn(Flux.empty());
        when(repository.insertBranch(any(BranchItem.class))).thenAnswer(call -> Mono.just(call.getArgument(0)));

        StepVerifier.create(service.addBranch(FRANCHISE_ID, "Centro"))
                .assertNext(view -> {
                    assertThat(view.franchiseId()).isEqualTo(FRANCHISE_ID);
                    assertThat(view.name()).isEqualTo("Centro");
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("addProduct fails when the branch does not exist")
    void addProductRequiresBranch() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranch(FRANCHISE_ID, "missing")).thenReturn(Mono.empty());

        StepVerifier.create(service.addProduct(FRANCHISE_ID, "missing", "Raspadita", 10))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOfSatisfying(NotFoundException.class,
                                e -> assertThat(e.key().resource()).isEqualTo("Branch")))
                .verify();

        verify(repository, never()).insertProduct(any());
    }

    @Test
    @DisplayName("addProduct rejects a duplicated product name inside the same branch")
    void addProductRejectsDuplicatedName() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranch(FRANCHISE_ID, BRANCH_ID)).thenReturn(Mono.just(branch(BRANCH_ID, "Centro")));
        when(repository.findProducts(FRANCHISE_ID, BRANCH_ID))
                .thenReturn(Flux.just(product(BRANCH_ID, PRODUCT_ID, "Raspadita", 5)));

        StepVerifier.create(service.addProduct(FRANCHISE_ID, BRANCH_ID, "raspadita", 7))
                .expectError(ConflictException.class)
                .verify();

        verify(repository, never()).insertProduct(any());
    }

    @Test
    @DisplayName("updateStock writes only stock and updatedAt and returns the stored row")
    void updateStockPatchesRow() {
        ProductItem stored = product(BRANCH_ID, PRODUCT_ID, "Raspadita", 99);
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranch(FRANCHISE_ID, BRANCH_ID)).thenReturn(Mono.just(branch(BRANCH_ID, "Centro")));
        when(repository.updateProduct(any(ProductItem.class))).thenReturn(Mono.just(stored));

        StepVerifier.create(service.updateStock(FRANCHISE_ID, BRANCH_ID, PRODUCT_ID, 99))
                .expectNextMatches(view -> view.stock() == 99 && view.id().equals(PRODUCT_ID))
                .verifyComplete();

        ArgumentCaptor<ProductItem> patch = ArgumentCaptor.forClass(ProductItem.class);
        verify(repository).updateProduct(patch.capture());
        assertThat(patch.getValue().getSk()).isEqualTo("PRODUCT#" + BRANCH_ID + "#" + PRODUCT_ID);
        assertThat(patch.getValue().getStock()).isEqualTo(99);
        assertThat(patch.getValue().getCreatedAt()).isNull();
    }

    @Test
    @DisplayName("updateStock propagates the 404 raised by the conditional write")
    void updateStockPropagatesNotFound() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranch(FRANCHISE_ID, BRANCH_ID)).thenReturn(Mono.just(branch(BRANCH_ID, "Centro")));
        when(repository.updateProduct(any(ProductItem.class))).thenReturn(
                Mono.error(new NotFoundException(
                        new NotFoundKey("Product", "id", "gone"))));

        StepVerifier.create(service.updateStock(FRANCHISE_ID, BRANCH_ID, "gone", 1))
                .expectError(NotFoundException.class)
                .verify();
    }

    @Test
    @DisplayName("deleteProduct delegates to the repository once the parents are verified")
    void deleteProductDelegates() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranch(FRANCHISE_ID, BRANCH_ID)).thenReturn(Mono.just(branch(BRANCH_ID, "Centro")));
        when(repository.deleteProduct(FRANCHISE_ID, BRANCH_ID, PRODUCT_ID)).thenReturn(Mono.empty());

        StepVerifier.create(service.deleteProduct(FRANCHISE_ID, BRANCH_ID, PRODUCT_ID))
                .verifyComplete();

        verify(repository).deleteProduct(FRANCHISE_ID, BRANCH_ID, PRODUCT_ID);
    }

    @Test
    @DisplayName("findTopStockPerBranch returns one product per branch, tagged with its branch")
    void topStockPerBranch() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranches(FRANCHISE_ID)).thenReturn(Flux.just(
                branch("b-north", "Nordoccidente"),
                branch("b-center", "Centro")));
        when(repository.findAllProducts(FRANCHISE_ID)).thenReturn(Flux.just(
                product("b-center", "p-1", "Raspadita", 12),
                product("b-center", "p-2", "Gaseosa", 40),
                product("b-north", "p-3", "Café", 7),
                product("b-north", "p-4", "Empanada", 7)));

        StepVerifier.create(service.findTopStockPerBranch(FRANCHISE_ID))
                .expectNextMatches(view -> view.branchName().equals("Centro")
                        && view.productName().equals("Gaseosa") && view.stock() == 40)
                // tie on stock: the alphabetically first name wins, so the report is stable
                .expectNextMatches(view -> view.branchName().equals("Nordoccidente")
                        && view.productName().equals("Café"))
                .verifyComplete();
    }

    @Test
    @DisplayName("findTopStockPerBranch fails when the franchise is unknown")
    void topStockRequiresFranchise() {
        when(repository.findFranchise("missing")).thenReturn(Mono.empty());

        StepVerifier.create(service.findTopStockPerBranch("missing"))
                .expectError(NotFoundException.class)
                .verify();
    }

    @Test
    @DisplayName("renameFranchise keeps the identifier and refreshes updatedAt")
    void renameFranchise() {
        FranchiseItem renamed = franchise(FRANCHISE_ID, "Nequi Antioquia");
        when(repository.findAllFranchises()).thenReturn(Flux.just(franchise(FRANCHISE_ID, "Nequi Medellin")));
        when(repository.updateFranchise(any(FranchiseItem.class))).thenReturn(Mono.just(renamed));

        StepVerifier.create(service.renameFranchise(FRANCHISE_ID, "Nequi Antioquia"))
                .expectNextMatches(view -> view.id().equals(FRANCHISE_ID)
                        && view.name().equals("Nequi Antioquia"))
                .verifyComplete();
    }

    @Test
    @DisplayName("renameProduct ignores the product being renamed when checking duplicates")
    void renameProductAllowsSameName() {
        when(repository.findFranchise(FRANCHISE_ID)).thenReturn(Mono.just(franchise(FRANCHISE_ID, "Nequi")));
        when(repository.findBranch(FRANCHISE_ID, BRANCH_ID)).thenReturn(Mono.just(branch(BRANCH_ID, "Centro")));
        when(repository.findProducts(FRANCHISE_ID, BRANCH_ID))
                .thenReturn(Flux.just(product(BRANCH_ID, PRODUCT_ID, "Raspadita", 5)));
        when(repository.updateProduct(any(ProductItem.class)))
                .thenReturn(Mono.just(product(BRANCH_ID, PRODUCT_ID, "Raspadita Grande", 5)));

        StepVerifier.create(service.renameProduct(FRANCHISE_ID, BRANCH_ID, PRODUCT_ID, "Raspadita Grande")
                        .map(ProductView::name))
                .expectNext("Raspadita Grande")
                .verifyComplete();
    }

    @Test
    @DisplayName("listFranchises sorts by name and maps rows to views")
    void listFranchisesSorted() {
        when(repository.findAllFranchises()).thenReturn(Flux.just(
                franchise("f-2", "Zenú"),
                franchise("f-1", "Nequi")));

        StepVerifier.create(service.listFranchises().map(FranchiseView::name))
                .expectNext("Nequi", "Zenú")
                .verifyComplete();
    }

    @Test
    @DisplayName("a blank name never reaches the repository")
    void blankNameIsRejected() {
        StepVerifier.create(service.createFranchise("   "))
                .expectError(IllegalArgumentException.class)
                .verify();

        verify(repository, never()).insertFranchise(any());
        verify(repository, never()).findAllFranchises();
    }

    // -------------------------------------------------------------------- fixtures

    private static FranchiseItem franchise(String id, String name) {
        return FranchiseItem.of(id, name, NOW.toString());
    }

    private static BranchItem branch(String id, String name) {
        return BranchItem.of(FRANCHISE_ID, id, name, NOW.toString());
    }

    private static ProductItem product(String branchId, String id, String name, long stock) {
        return ProductItem.of(FRANCHISE_ID, branchId, id, name, stock, NOW.toString());
    }
}
