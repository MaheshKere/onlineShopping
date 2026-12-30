package com.shopsphere.product;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles({"postgres", "migrate"})
@EnabledIfEnvironmentVariable(named = "CATALOG_MIGRATION_PASSWORD", matches = ".+")
@Transactional
class ProductRepositoryTests {
    private final ProductRepository products;
    private final EntityManager em;

    @Autowired
    ProductRepositoryTests(ProductRepository products, EntityManager em) {
        this.products = products;
        this.em = em;
    }

    @Test
    void savesNewProductAndReloadsByIdAndExactSku() {
        Product product = sample();
        Product saved = products.save(product);
        assertThat(saved).isSameAs(product);
        assertThat(saved.getId()).isPositive();
        em.flush();
        em.clear();

        Product byId = products.findById(saved.getId()).orElseThrow();
        assertThat(byId).isNotSameAs(saved);
        assertThat(byId.getPrice()).isEqualByComparingTo("19.90");
        em.clear();
        assertThat(products.findBySku(saved.getSku())).get()
                .extracting(Product::getId).isEqualTo(saved.getId());
        assertThat(products.findBySku(saved.getSku().toLowerCase(java.util.Locale.ROOT))).isEmpty();
    }

    @Test
    void savingDetachedProductReturnsManagedCopy() {
        Product original = products.save(sample());
        em.flush();
        em.clear();

        Product merged = products.save(original);
        assertThat(merged).isNotSameAs(original);
        assertThat(merged.getId()).isEqualTo(original.getId());
        assertThat(em.contains(original)).isFalse();
        assertThat(em.contains(merged)).isTrue();
    }

    @Test
    void translatesDuplicateSkuConstraintViolation() {
        Product first = products.save(sample());
        Product duplicate = new Product(first.getSku(), "Other", BigDecimal.ONE, "INR");
        assertThatThrownBy(() -> products.save(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Product sample() {
        return new Product("SKU-" + UUID.randomUUID(), "Sample", new BigDecimal("19.90"), "INR");
    }
}
