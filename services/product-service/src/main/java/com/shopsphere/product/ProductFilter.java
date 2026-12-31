package com.shopsphere.product;

import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import org.hibernate.validator.constraints.CodePointLength;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Locale;

public record ProductFilter(
        @CodePointLength(max = 200) String name,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal minPrice,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal maxPrice) {

    public ProductFilter {
        if (name != null) {
            name = name.isBlank() ? null : name.strip();
        }
        if (minPrice != null && minPrice.scale() > 2) {
            minPrice = minPrice.stripTrailingZeros();
        }
        if (maxPrice != null && maxPrice.scale() > 2) {
            maxPrice = maxPrice.stripTrailingZeros();
        }
    }

    @AssertTrue(message = "minPrice must not exceed maxPrice")
    public boolean isPriceRangeValid() {
        return minPrice == null || maxPrice == null || minPrice.compareTo(maxPrice) <= 0;
    }

    Specification<Product> specification() {
        return (root, query, cb) -> {
            var conditions = new ArrayList<Predicate>();
            if (name != null) {
                String literal = name.toLowerCase(Locale.ROOT).replace("!", "!!")
                        .replace("%", "!%").replace("_", "!_");
                conditions.add(cb.like(cb.lower(root.get("name")), "%" + literal + "%", '!'));
            }
            if (minPrice != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                conditions.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            return conditions.isEmpty() ? null : cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
