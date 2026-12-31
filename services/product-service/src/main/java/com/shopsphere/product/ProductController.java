package com.shopsphere.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.hibernate.validator.constraints.CodePointLength;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;

@RestController
@Profile("dev")
class ProductController {
    private final ProductService service;

    ProductController(ProductService service) {
        this.service = service;
    }

    record CreateProduct(
            @NotBlank @CodePointLength(max = 64)
            @Pattern(regexp = "(?s)\\P{javaWhitespace}(?:.*\\P{javaWhitespace})?",
                    message = "must start and end with a non-whitespace character") String sku,
            @NotBlank @CodePointLength(max = 200) String name,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
            @Positive Long categoryId) {
        CreateProduct {
            // Ignore insignificant zeros without rounding fractional cents.
            if (price != null && price.scale() > 2) {
                price = price.stripTrailingZeros();
            }
        }
    }

    record CategoryResponse(Long id, String name) {}

    record ProductResponse(Long id, String sku, String name, BigDecimal price, String currency,
                           CategoryResponse category) {
        static ProductResponse from(Product product) {
            Category category = product.getCategory();
            return new ProductResponse(product.getId(), product.getSku(), product.getName(),
                    product.getPrice(), product.getCurrency(), category == null ? null
                            : new CategoryResponse(category.getId(), category.getName()));
        }
    }

    record ProductPage(List<ProductResponse> items, int page, int size, long totalElements,
                       int totalPages, boolean hasNext) {}

    @GetMapping(path = "/api/products", produces = "application/json")
    ProductPage list(@Valid @ModelAttribute ProductFilter filter,
                     @RequestParam(defaultValue = "0") @PositiveOrZero @Max(10000) int page,
                     @RequestParam(defaultValue = "20") @Positive @Max(100) int size,
                     @RequestParam(defaultValue = "id") @Pattern(regexp = "id|sku|name|price") String sort,
                     @RequestParam(defaultValue = "asc") @Pattern(regexp = "asc|desc") String direction) {
        var result = service.list(filter, page, size, sort, direction).map(ProductResponse::from);
        return new ProductPage(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.hasNext());
    }

    @GetMapping(path = "/api/products/{id}", produces = "application/json")
    ProductResponse getById(@PathVariable @Positive long id) {
        return ProductResponse.from(service.getById(id));
    }

    @PostMapping(path = "/api/products", consumes = "application/json", produces = "application/json")
    ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProduct request) {
        Product product = new Product(request.sku(), request.name(), request.price(), request.currency());

        Product saved = service.create(product, request.categoryId());
        return ResponseEntity.created(URI.create("/api/products/" + saved.getId()))
                .body(ProductResponse.from(saved));
    }
}
