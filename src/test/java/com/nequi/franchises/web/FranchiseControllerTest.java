package com.nequi.franchises.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nequi.franchises.domain.error.ConflictException;
import com.nequi.franchises.domain.error.NotFoundException;
import com.nequi.franchises.domain.error.NotFoundKey;
import com.nequi.franchises.domain.view.BranchView;
import com.nequi.franchises.domain.view.FranchiseDetailView;
import com.nequi.franchises.domain.view.FranchiseView;
import com.nequi.franchises.domain.view.ProductView;
import com.nequi.franchises.domain.view.TopStockProductView;
import com.nequi.franchises.service.FranchiseService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest(FranchiseController.class)
class FranchiseControllerTest {

    private static final String BASE = "/api/v1/franchises";
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");

    @MockitoBean
    private FranchiseService service;

    @Autowired
    private WebTestClient client;

    @Test
    @DisplayName("POST /franchises creates and answers 201 with a Location header")
    void createFranchise() {
        when(service.createFranchise("Nequi Medellin")).thenReturn(Mono.just(franchise("f-1", "Nequi Medellin")));

        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Nequi Medellin\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueEquals("Location", BASE + "/f-1")
                .expectBody()
                .jsonPath("$.id").isEqualTo("f-1")
                .jsonPath("$.name").isEqualTo("Nequi Medellin")
                .jsonPath("$.createdAt").isEqualTo(NOW.toString());
    }

    @Test
    @DisplayName("POST /franchises with a blank name answers 400 with the offending field")
    void createFranchiseValidatesName() {
        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_FAILED")
                .jsonPath("$.title").isEqualTo("Validation failed")
                .jsonPath("$.errors[0].field").isEqualTo("name");

        verify(service, never()).createFranchise(any());
    }

    @Test
    @DisplayName("an error signalled inside the pipeline with IllegalArgumentException answers 400")
    void illegalArgumentInsidePipelineIsBadRequest() {
        when(service.createFranchise("Nequi Medellin"))
                .thenReturn(Mono.error(new IllegalArgumentException("name must not be blank")));

        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Nequi Medellin\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_FAILED")
                .jsonPath("$.title").isEqualTo("Validation failed")
                .jsonPath("$.detail").isEqualTo("name must not be blank");
    }

    @Test
    @DisplayName("POST /franchises with a malformed body answers 400 INVALID_BODY")
    void createFranchiseMalformedBody() {
        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("INVALID_BODY");
    }

    @Test
    @DisplayName("a duplicated name answers 409 as a problem detail")
    void duplicatedNameConflicts() {
        when(service.createFranchise(any())).thenReturn(
                Mono.error(new ConflictException("Franchise named 'Nequi' already exists")));

        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Nequi\"}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.code").isEqualTo("DUPLICATE_NAME")
                .jsonPath("$.status").isEqualTo(409);
    }

    @Test
    @DisplayName("an unknown franchise answers 404 with resource details")
    void unknownFranchise() {
        when(service.findFranchise("missing")).thenReturn(
                Mono.error(new NotFoundException(new NotFoundKey("Franchise", "id", "missing"))));

        client.get().uri(BASE + "/missing")
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.code").isEqualTo("RESOURCE_NOT_FOUND")
                .jsonPath("$.resource").isEqualTo("Franchise")
                .jsonPath("$.value").isEqualTo("missing");
    }

    @Test
    @DisplayName("GET /franchises/{id} returns the aggregate with branches and products")
    void getFranchise() {
        BranchView branch = new BranchView("b-1", "f-1", "Centro", NOW, NOW);
        ProductView product = new ProductView("p-1", "f-1", "b-1", "Raspadita", 3, NOW, NOW);
        when(service.findFranchise("f-1")).thenReturn(Mono.just(new FranchiseDetailView(
                franchise("f-1", "Nequi"),
                List.of(new FranchiseDetailView.BranchWithProductsView(branch, List.of(product))))));

        client.get().uri(BASE + "/f-1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.franchise.name").isEqualTo("Nequi")
                .jsonPath("$.branches[0].branch.name").isEqualTo("Centro")
                .jsonPath("$.branches[0].products[0].stock").isEqualTo(3);
    }

    @Test
    @DisplayName("POST branches and products answer 201 with nested Location headers")
    void createNestedResources() {
        when(service.addBranch(eq("f-1"), any())).thenReturn(Mono.just(new BranchView("b-1", "f-1", "Centro", NOW, NOW)));
        when(service.addProduct(eq("f-1"), eq("b-1"), any(), anyLong()))
                .thenReturn(Mono.just(new ProductView("p-1", "f-1", "b-1", "Raspadita", 10, NOW, NOW)));

        client.post().uri(BASE + "/f-1/branches")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Centro\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueEquals("Location", BASE + "/f-1/branches/b-1");

        client.post().uri(BASE + "/f-1/branches/b-1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Raspadita\",\"stock\":10}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueEquals("Location", BASE + "/f-1/branches/b-1/products/p-1");
    }

    @Test
    @DisplayName("a negative stock is rejected before touching the service")
    void negativeStockIsRejected() {
        client.post().uri(BASE + "/f-1/branches/b-1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Raspadita\",\"stock\":-1}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("stock");

        verify(service, never()).addProduct(any(), any(), any(), anyLong());
    }

    @Test
    @DisplayName("a missing stock is rejected")
    void missingStockIsRejected() {
        client.post().uri(BASE + "/f-1/branches/b-1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Raspadita\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("stock");
    }

    @Test
    @DisplayName("PUT stock updates the product and answers the new value")
    void updateStock() {
        when(service.updateStock("f-1", "b-1", "p-1", 42))
                .thenReturn(Mono.just(new ProductView("p-1", "f-1", "b-1", "Raspadita", 42, NOW, NOW)));

        client.put().uri(BASE + "/f-1/branches/b-1/products/p-1/stock")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"stock\":42}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.stock").isEqualTo(42);
    }

    @Test
    @DisplayName("DELETE product answers 204 with an empty body")
    void deleteProduct() {
        when(service.deleteProduct("f-1", "b-1", "p-1")).thenReturn(Mono.empty());

        client.delete().uri(BASE + "/f-1/branches/b-1/products/p-1")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();
    }

    @Test
    @DisplayName("GET top-stock-per-branch lists one product per branch with its branch")
    void topStockPerBranch() {
        when(service.findTopStockPerBranch("f-1")).thenReturn(Flux.just(
                new TopStockProductView("b-1", "Centro", "p-1", "Gaseosa", 40),
                new TopStockProductView("b-2", "Nordoccidente", "p-2", "Café", 7)));

        client.get().uri(BASE + "/f-1/top-stock-per-branch")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].branchName").isEqualTo("Centro")
                .jsonPath("$[0].productName").isEqualTo("Gaseosa")
                .jsonPath("$[1].branchId").isEqualTo("b-2");
    }

    @Test
    @DisplayName("rename endpoints expose the three name updates")
    void renameEndpoints() {
        when(service.renameFranchise(eq("f-1"), any())).thenReturn(Mono.just(franchise("f-1", "Nequi Antioquia")));
        when(service.renameBranch(eq("f-1"), eq("b-1"), any()))
                .thenReturn(Mono.just(new BranchView("b-1", "f-1", "Sur", NOW, NOW)));
        when(service.renameProduct(eq("f-1"), eq("b-1"), eq("p-1"), any()))
                .thenReturn(Mono.just(new ProductView("p-1", "f-1", "b-1", "Gaseosa", 5, NOW, NOW)));

        client.put().uri(BASE + "/f-1").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Nequi Antioquia\"}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.name").isEqualTo("Nequi Antioquia");

        client.put().uri(BASE + "/f-1/branches/b-1").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Sur\"}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.name").isEqualTo("Sur");

        client.put().uri(BASE + "/f-1/branches/b-1/products/p-1").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"Gaseosa\"}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.name").isEqualTo("Gaseosa");
    }

    private static FranchiseView franchise(String id, String name) {
        return new FranchiseView(id, name, NOW, NOW);
    }
}
