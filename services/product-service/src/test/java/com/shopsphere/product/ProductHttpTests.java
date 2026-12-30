package com.shopsphere.product;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "catalog.write-token=local-test-token-for-http-tests-only")
@ActiveProfiles({"dev", "migrate"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "CATALOG_MIGRATION_PASSWORD", matches = ".+")
class ProductHttpTests {
    private static final String AUTH = "Bearer local-test-token-for-http-tests-only";

    @Test
    @Transactional
    void readsCreatedListingWithoutWriteToken(@Autowired MockMvc mvc, @Autowired jakarta.persistence.EntityManager em)
            throws Exception {
        var created = mvc.perform(submit("GET-" + UUID.randomUUID(), "19.90").header("Authorization", AUTH))
                .andExpect(status().isCreated()).andReturn().getResponse();
        em.flush();
        em.clear();
        mvc.perform(get(created.getHeader("Location")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(created.getContentAsString()));
    }

    @Test
    void missingProductReturnsProblem(@Autowired MockMvc mvc) throws Exception {
        String path = "/api/products/" + Long.MAX_VALUE;
        mvc.perform(get(path))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.type").value("urn:shopsphere:catalog:product-not-found"))
                .andExpect(jsonPath("$.instance").value(path));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "9223372036854775808"})
    void invalidIdReturnsBadRequest(String id, @Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/products/{id}", id))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void rejectsUnauthenticatedHttpBeforeParsing(@LocalServerPort int port) {
        var response = new TestRestTemplate().postForEntity(
                "http://127.0.0.1:" + port + "/api/products", "invalid", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getFirst("WWW-Authenticate")).isEqualTo("Bearer");
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).contains("urn:shopsphere:catalog:authentication-required");
    }

    @Test
    void unsupportedContentTypeUsesMvcProblemDetail(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(post("/api/products").header("Authorization", AUTH)
                        .contentType(MediaType.TEXT_PLAIN).content("invalid"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(415));
    }

    @Test
    void realHttpReturnsSafeValidationProblem(@LocalServerPort int port) throws Exception {
        var headers = new org.springframework.http.HttpHeaders();
        headers.set("Authorization", AUTH);
        headers.setContentType(MediaType.APPLICATION_JSON);
        var body = new org.springframework.http.HttpEntity<>("{\"currency\":\"private-input\"}", headers);
        var response = new TestRestTemplate().postForEntity(
                "http://127.0.0.1:" + port + "/api/products", body, String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("urn:shopsphere:catalog:validation-failed", "errors")
                .doesNotContain("private-input", "Exception", "rejectedValue");
    }

    @Test
    void rejectsWrongToken(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(submit("SKU", "1").header("Authorization", "Bearer incorrect"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.instance").value("/api/products"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("incorrect"))));
    }

    @ParameterizedTest
    @CsvSource({
            "sku, ' SKU', Item, 1, INR",
            "sku, 'SKU ', Item, 1, INR",
            "sku, '', Item, 1, INR",
            "name, SKU, '  ', 1, INR",
            "price, SKU, Item, -1, INR",
            "price, SKU, Item, 19.901, INR",
            "price, SKU, Item, 10000000000, INR",
            "price, SKU, Item, null, INR",
            "currency, SKU, Item, 1, inr",
            "currency, SKU, Item, 1, US"
    })
    @Transactional
    void rejectsInvalidFields(String field, String sku, String name, String price, String currency,
                              @Autowired MockMvc mvc) throws Exception {
        String json = """
                {"sku":"%s","name":"%s","price":%s,"currency":"%s"}
                """.formatted(sku, name, price, currency);
        var result = mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", AUTH).content(json))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(result.getResolvedException()).isInstanceOfSatisfying(MethodArgumentNotValidException.class,
                ex -> assertThat(ex.getBindingResult().getFieldError(field)).isNotNull());
    }

    @Test
    void rejectsMissingFieldsAndMalformedJson(@Autowired MockMvc mvc) throws Exception {
        var result = mvc.perform(post("/api/products").header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:shopsphere:catalog:validation-failed"))
                .andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.contains(
                        "currency", "name", "price", "sku")))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty())
                .andReturn();
        assertThat(result.getResolvedException()).isInstanceOfSatisfying(MethodArgumentNotValidException.class,
                ex -> assertThat(ex.getBindingResult().getFieldErrors()).extracting("field")
                        .contains("sku", "name", "price", "currency"));
        mvc.perform(post("/api/products").header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:shopsphere:catalog:unreadable-body"));
    }

    @Test
    @Transactional
    void checksUnicodeLengthBoundaries(@Autowired MockMvc mvc) throws Exception {
        String sku = UUID.randomUUID() + "X".repeat(28);
        String name = "a".repeat(199) + "\uD83D\uDE80";
        String template = """
                {"sku":"%s","name":"%s","price":9999999999.99,"currency":"INR"}
                """;
        mvc.perform(post("/api/products").header("Authorization", AUTH).contentType(MediaType.APPLICATION_JSON)
                        .content(template.formatted(sku + "X", name + "X")))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(result.getResolvedException())
                        .isInstanceOfSatisfying(MethodArgumentNotValidException.class,
                                ex -> assertThat(ex.getBindingResult().getFieldErrors()).extracting("field")
                                        .contains("sku", "name")));
        mvc.perform(post("/api/products").header("Authorization", AUTH).contentType(MediaType.APPLICATION_JSON)
                        .content(template.formatted(sku, name)))
                .andExpect(status().isCreated());
    }

    @Test
    @Transactional
    void createsAndRejectsDuplicate(@Autowired MockMvc mvc, @Autowired ProductRepository repository) throws Exception {
        String sku = "HTTP-" + UUID.randomUUID();
        var result = mvc.perform(submit(sku, "19.900").header("Authorization", AUTH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(sku))
                .andExpect(jsonPath("$.price").value(19.90))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andReturn();
        Long id = repository.findBySku(sku).orElseThrow().getId();
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/api/products/" + id);
        mvc.perform(submit(sku, "19.90").header("Authorization", AUTH))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:shopsphere:catalog:duplicate-sku"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("A product with this SKU already exists."));
    }

    private MockHttpServletRequestBuilder submit(String sku, String price) {
        return post("/api/products").contentType(MediaType.APPLICATION_JSON).content("""
                {"sku":"%s","name":"Test item","price":%s,"currency":"INR"}
                """.formatted(sku, price));
    }
}
