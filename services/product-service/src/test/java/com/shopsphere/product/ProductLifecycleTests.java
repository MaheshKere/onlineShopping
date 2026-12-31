package com.shopsphere.product;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles({"postgres", "migrate"})
@EnabledIfEnvironmentVariable(named = "CATALOG_MIGRATION_PASSWORD", matches = ".+")
@Transactional
class ProductLifecycleTests {
    @Test
    void tracksOnlyManagedInstances(@Autowired EntityManager em, @Autowired ProductRepository products) {
        Product original = sample();
        assertThat(em.contains(original)).isFalse();
        em.persist(original);
        assertThat(em.contains(original)).isTrue();
        Long id = original.getId();
        assertThat(products.findById(id)).containsSame(original);

        em.detach(original);
        assertThat(em.contains(original)).isFalse();
        original.changePrice(BigDecimal.TEN);
        em.flush();

        Product reloaded = products.findById(id).orElseThrow();
        assertThat(reloaded).isNotSameAs(original);
        assertThat(reloaded.getPrice()).isEqualByComparingTo("1.00");
        assertThat(products.findById(id)).containsSame(reloaded);

        em.remove(reloaded);
        assertThat(em.contains(reloaded)).isFalse();
        assertThat(em.find(Product.class, id)).isNull();
        // End without flushing a DELETE. The runtime role has no DELETE grant.
        TestTransaction.flagForRollback();
        TestTransaction.end();
    }

    @Test
    void flushWritesWithoutSaveButRollbackUndoesBothWrites(@Autowired EntityManager em,
                                                           @Autowired JdbcTemplate jdbc) {
        Product product = sample();
        em.persist(product);
        product.changePrice(new BigDecimal("2.50"));

        // JDBC shares the transaction and bypasses Hibernate's identity map and auto-flush.
        String sql = "select price from products where id = ?";
        assertThat(jdbc.queryForObject(sql, BigDecimal.class, product.getId())).isEqualByComparingTo("1.00");
        em.flush();
        assertThat(jdbc.queryForObject(sql, BigDecimal.class, product.getId())).isEqualByComparingTo("2.50");

        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertThat(jdbc.queryForObject("select count(*) from products where id = ?", Long.class,
                product.getId())).isZero();
    }

    private static Product sample() {
        return new Product(UUID.randomUUID().toString(), "Lifecycle test", BigDecimal.ONE, "INR");
    }
}
