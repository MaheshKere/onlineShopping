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

import java.math.BigDecimal;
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
    void createsAndListsCategorizedProduct(@Autowired MockMvc mvc, @Autowired jakarta.persistence.EntityManager em)
            throws Exception {
        String marker = UUID.randomUUID().toString();
        Category category = new Category(marker);
        em.persist(category);
        em.clear();
        var response = mvc.perform(post("/api/products").header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"sku":"%s","name":"%s","price":1,"currency":"INR","categoryId":%d}
                                """.formatted(marker, marker, category.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category.name").value(marker))
                .andReturn().getResponse();
        em.clear();
        mvc.perform(get(response.getHeader("Location")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category.id").value(category.getId()));
        em.clear();
        mvc.perform(get("/api/products").param("name", marker))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].category.name").value(marker));
    }

    @Test
    @Transactional
    void rejectsUnknownCategory(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(post("/api/products").header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"sku":"test","name":"Test","price":1,"currency":"INR","categoryId":9223372036854775807}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:shopsphere:catalog:unknown-category"));
    }

    @Test
    @Transactional
    void filtersBeforeSortingPagingAndCounting(@Autowired MockMvc mvc, @Autowired ProductRepository products)
            throws Exception {
        String marker = UUID.randomUUID().toString();
        for (int price : new int[]{9, 10, 20, 21}) {
            products.save(new Product(UUID.randomUUID().toString(), "Desk " + marker + " Lamp",
                    BigDecimal.valueOf(price), "INR"));
        }
        products.save(new Product(UUID.randomUUID().toString(), marker + " Chair", BigDecimal.TEN, "INR"));

        String query = "/api/products?name=" + marker + "%20LAMP";
        mvc.perform(get("/api/products").param("name", "  " + marker + " LAMP  ")
                        .param("minPrice", "10.000").param("maxPrice", "20")
                        .param("size", "1").param("page", "1").param("sort", "price"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].price").value(20))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(false));
        mvc.perform(get(java.net.URI.create(query + "&minPrice=20")))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get(java.net.URI.create(query + "&maxPrice=10")))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get(java.net.URI.create(query + "&minPrice=11&maxPrice=11")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @Transactional
    void treatsLikeMetacharactersLiterally(@Autowired MockMvc mvc, @Autowired ProductRepository products)
            throws Exception {
        String prefix = UUID.randomUUID().toString();
        Product match = products.save(new Product(prefix, prefix + "!%_", BigDecimal.ONE, "INR"));
        products.save(new Product(UUID.randomUUID().toString(), prefix + "!abc", BigDecimal.ONE, "INR"));
        mvc.perform(get("/api/products").param("name", prefix + "!%_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(match.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"minPrice=-1", "maxPrice=-0.01", "minPrice=1.001", "maxPrice=10000000000",
            "minPrice=100&maxPrice=99", "minPrice=abc"})
    void rejectsInvalidPriceFilters(String query, @Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/products?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void rejectsLongNamesAndHidesBindingDetails(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/products").param("name", "x".repeat(201)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("maxPrice", "private-input"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("private-input"))));
    }

    @Test
    void listsDefaultPageOverHttp(@LocalServerPort int port) {
        var response = new TestRestTemplate().getForEntity(
                "http://127.0.0.1:" + port + "/api/products", ProductController.ProductPage.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = response.getBody();
        assertThat(body.page()).isZero();
        assertThat(body.size()).isEqualTo(20);
        assertThat(body.items()).hasSizeLessThanOrEqualTo(20)
                .extracting(ProductController.ProductResponse::id).isSorted();
    }

    @Test
    @Transactional
    void breaksPriceTiesAcrossPages(@Autowired ProductRepository products, @Autowired MockMvc mvc,
                                    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc) throws Exception {
        long before = jdbc.queryForObject("select count(*) from products", Long.class);
        BigDecimal maximum = new BigDecimal("9999999999.99");
        Product first = products.save(new Product(UUID.randomUUID().toString(), "Tie", maximum, "INR"));
        Product second = products.save(new Product(UUID.randomUUID().toString(), "Tie", maximum, "INR"));
        String path = "/api/products?size=1&sort=price&direction=desc&page=";
        mvc.perform(get(path + "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(second.getId()))
                .andExpect(jsonPath("$.totalElements").value(before + 2))
                .andExpect(jsonPath("$.totalPages").value(before + 2))
                .andExpect(jsonPath("$.hasNext").value(true));
        mvc.perform(get(path + "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items[0].id").value(first.getId()));
    }

    @Test
    void acceptsUpperBounds(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/products?page=10000&size=100&sort=name"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(10000))
                .andExpect(jsonPath("$.size").value(100));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=10001", "page=text", "size=0", "size=101",
            "sort=unknown", "sort=price,id", "direction=sideways"})
    void rejectsInvalidPageParameters(String query, @Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/products?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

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
