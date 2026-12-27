package com.shopsphere.product;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles({"postgres", "migrate"})
@EnabledIfEnvironmentVariable(named = "CATALOG_MIGRATION_PASSWORD", matches = ".+")
class ProductMappingTests {
    @Test
    @Transactional
    void reloadsGeneratedIdentityAndExactPrice(@Autowired EntityManager em) {
        Product product = new Product(UUID.randomUUID().toString(), "Sample", new BigDecimal("9999999999.99"), "INR");
        em.persist(product);
        em.flush();
        assertThat(product.getId()).isPositive();
        em.clear();

        Product loaded = em.find(Product.class, product.getId());
        assertThat(loaded).isNotSameAs(product);
        assertThat(loaded).usingRecursiveComparison().isEqualTo(product);
    }
}
