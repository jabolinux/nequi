package com.nequi.franchises;

import static org.assertj.core.api.Assertions.assertThat;

import com.nequi.franchises.domain.view.BranchView;
import com.nequi.franchises.domain.view.FranchiseDetailView;
import com.nequi.franchises.domain.view.FranchiseView;
import com.nequi.franchises.domain.view.ProductView;
import com.nequi.franchises.domain.view.TopStockProductView;
import com.nequi.franchises.support.DynamoDbEndpoint;
import com.nequi.franchises.support.RequiresDynamoDb;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

/**
 * End to end test of the whole pipeline (controller, service, DynamoDB adapter)
 * against a real DynamoDB engine: Floci, the local AWS emulator used by this
 * project. Any other DynamoDB endpoint can be used with
 * {@code TEST_DYNAMODB_ENDPOINT}.
 *
 * <p>The table name is unique per run and dropped afterwards, so the suite is
 * repeatable even when the emulator keeps data between runs.
 */
@RequiresDynamoDb
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FranchiseApiIntegrationTest {

    private static final String BASE = "/api/v1/franchises";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final String TABLE = "nequi-franchises-it-" + System.currentTimeMillis();

    @DynamicPropertySource
    static void dynamoDbProperties(DynamicPropertyRegistry registry) {
        registry.add("nequi.aws.endpoint", DynamoDbEndpoint::resolve);
        registry.add("nequi.aws.table", () -> TABLE);
        registry.add("nequi.aws.create-table-if-missing", () -> "true");
    }

    @Autowired
    private WebTestClient client;

    @AfterAll
    static void dropTable() {
        URI endpoint = URI.create(DynamoDbEndpoint.resolve());
        try (DynamoDbClient dynamoDb = DynamoDbClient.builder()
                .endpointOverride(endpoint)
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test", "test")))
                .build()) {
            dynamoDb.deleteTable(b -> b.tableName(TABLE));
        } catch (RuntimeException e) {
            System.err.println("Could not drop test table " + TABLE + ": " + e.getMessage());
        }
    }

    @Test
    @Order(1)
    @DisplayName("the full lifecycle of a franchise works against a real DynamoDB engine")
    void fullLifecycle() {
        FranchiseView franchise = createFranchise("Nequi Antioquia");
        BranchView centro = createBranch(franchise.id(), "Centro");
        BranchView north = createBranch(franchise.id(), "Nordoccidente");

        ProductView gaseosa = createProduct(franchise.id(), centro.id(), "Gaseosa", 40);
        ProductView raspadita = createProduct(franchise.id(), centro.id(), "Raspadita", 12);
        createProduct(franchise.id(), north.id(), "Café", 7);
        createProduct(franchise.id(), north.id(), "Empanada", 7);

        // criterion 7: the product with the most stock of each branch, tagged with its branch
        List<TopStockProductView> top = topProducts(franchise.id());
        assertThat(top).extracting(TopStockProductView::branchName).containsExactly("Centro", "Nordoccidente");
        assertThat(top.get(0).productName()).isEqualTo("Gaseosa");
        assertThat(top.get(0).stock()).isEqualTo(40);
        assertThat(top.get(0).branchId()).isEqualTo(centro.id());
        // equal stock is broken by name, so the report is reproducible
        assertThat(top.get(1).productName()).isEqualTo("Café");

        // criterion 6: change the stock and watch the report follow the new value
        updateStock(franchise.id(), centro.id(), gaseosa.id(), 5);
        assertThat(topProducts(franchise.id()).get(0).productName()).isEqualTo("Raspadita");

        // criterion 5: remove a product
        client.delete().uri(BASE + "/" + franchise.id() + "/branches/" + centro.id() + "/products/" + raspadita.id())
                .exchange().expectStatus().isNoContent();
        assertThat(products(franchise.id(), centro.id())).extracting(ProductView::name).containsExactly("Gaseosa");

        // extras: rename franchise, branch and product
        client.put().uri(BASE + "/" + franchise.id())
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Nequi EAFIT\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(franchise.id()).jsonPath("$.name").isEqualTo("Nequi EAFIT");

        client.put().uri(BASE + "/" + franchise.id() + "/branches/" + north.id())
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Itagui\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(north.id()).jsonPath("$.name").isEqualTo("Itagui");

        client.put().uri(BASE + "/" + franchise.id() + "/branches/" + centro.id() + "/products/" + gaseosa.id())
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Gaseosa Grande\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Gaseosa Grande").jsonPath("$.stock").isEqualTo(5);

        // the aggregate reads back consistently
        FranchiseDetailView detail = client.get().uri(BASE + "/" + franchise.id())
                .exchange().expectStatus().isOk()
                .returnResult(FranchiseDetailView.class).getResponseBody().blockFirst(TIMEOUT);
        assertThat(detail.franchise().name()).isEqualTo("Nequi EAFIT");
        assertThat(detail.branches()).extracting(view -> view.branch().name()).containsExactly("Centro", "Itagui");
        assertThat(detail.branches().get(0).products()).extracting(ProductView::name).containsExactly("Gaseosa Grande");
    }

    @Test
    @Order(2)
    @DisplayName("unknown parents answer 404 and duplicated names answer 409")
    void errorPaths() {
        FranchiseView franchise = createFranchise("Zenú");
        BranchView branch = createBranch(franchise.id(), "Centro");
        createProduct(franchise.id(), branch.id(), "Raspadita", 1);

        client.get().uri(BASE + "/00000000-0000-0000-0000-000000000000")
                .exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("RESOURCE_NOT_FOUND");

        client.post().uri(BASE + "/00000000-0000-0000-0000-000000000000/branches")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Centro\"}")
                .exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.resource").isEqualTo("Franchise");

        client.post().uri(BASE + "/" + franchise.id() + "/branches/" + branch.id() + "/products")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"raspadita\",\"stock\":2}")
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("DUPLICATE_NAME");

        client.put().uri(BASE + "/" + franchise.id() + "/branches/" + branch.id()
                        + "/products/00000000-0000-0000-0000-000000000000/stock")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"stock\":2}")
                .exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.resource").isEqualTo("Product");

        client.delete().uri(BASE + "/" + franchise.id() + "/branches/" + branch.id()
                        + "/products/00000000-0000-0000-0000-000000000000")
                .exchange().expectStatus().isNotFound();

        client.post().uri(BASE + "/" + franchise.id() + "/branches")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"centro\"}")
                .exchange().expectStatus().isEqualTo(409);

        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Zenú\"}")
                .exchange().expectStatus().isEqualTo(409);

        client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"\"}")
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @Order(3)
    @DisplayName("deleting a franchise removes its branches and products")
    void deleteFranchiseCascades() {
        FranchiseView franchise = createFranchise("Sofia");
        BranchView branch = createBranch(franchise.id(), "Nordoccidente");
        createProduct(franchise.id(), branch.id(), "Baloto", 3);

        client.delete().uri(BASE + "/" + franchise.id())
                .exchange().expectStatus().isNoContent();

        client.get().uri(BASE + "/" + franchise.id())
                .exchange().expectStatus().isNotFound();
    }

    // -------------------------------------------------------------------- helpers

    private FranchiseView createFranchise(String name) {
        return client.post().uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"" + name + "\"}")
                .exchange().expectStatus().isCreated()
                .returnResult(FranchiseView.class).getResponseBody().blockFirst(TIMEOUT);
    }

    private BranchView createBranch(String franchiseId, String name) {
        return client.post().uri(BASE + "/" + franchiseId + "/branches")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"" + name + "\"}")
                .exchange().expectStatus().isCreated()
                .returnResult(BranchView.class).getResponseBody().blockFirst(TIMEOUT);
    }

    private ProductView createProduct(String franchiseId, String branchId, String name, long stock) {
        return client.post().uri(BASE + "/" + franchiseId + "/branches/" + branchId + "/products")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"" + name + "\",\"stock\":" + stock + "}")
                .exchange().expectStatus().isCreated()
                .returnResult(ProductView.class).getResponseBody().blockFirst(TIMEOUT);
    }

    private void updateStock(String franchiseId, String branchId, String productId, long stock) {
        client.put().uri(BASE + "/" + franchiseId + "/branches/" + branchId + "/products/" + productId + "/stock")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"stock\":" + stock + "}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.stock").isEqualTo(stock);
    }

    private List<ProductView> products(String franchiseId, String branchId) {
        return client.get().uri(BASE + "/" + franchiseId + "/branches/" + branchId + "/products")
                .exchange().expectStatus().isOk()
                .returnResult(ProductView.class).getResponseBody().collectList().block(TIMEOUT);
    }

    private List<TopStockProductView> topProducts(String franchiseId) {
        return client.get().uri(BASE + "/" + franchiseId + "/top-stock-per-branch")
                .exchange().expectStatus().isOk()
                .returnResult(TopStockProductView.class).getResponseBody().collectList().block(TIMEOUT);
    }
}
