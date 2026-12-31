package com.shopsphere.product;

import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles({"postgres", "migrate"})
@EnabledIfEnvironmentVariable(named = "CATALOG_MIGRATION_PASSWORD", matches = ".+")
@Transactional
class CategoryFetchTests {
    @Test
    void fetchesThreeDistinctCategoriesInOneContentQuery(@Autowired EntityManager em,
                                                         @Autowired ProductService service) {
        String marker = UUID.randomUUID().toString();
        for (int i = 0; i < 3; i++) {
            Category category = new Category(marker + i);
            em.persist(category);
            Product product = new Product(marker + i, marker, BigDecimal.ONE, "INR");
            product.assignCategory(category);
            em.persist(product);
        }
        em.flush();
        em.clear();
        var statistics = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        long start = statistics.getPrepareStatementCount();
        var lazy = em.createQuery("select p from Product p where p.name = :name order by p.id", Product.class)
                .setParameter("name", marker).setMaxResults(10).getResultList();
        assertThat(lazy).hasSize(3);
        assertThat(Hibernate.isInitialized(lazy.getFirst().getCategory())).isFalse();
        var names = lazy.stream().map(p -> p.getCategory().getName()).toList();
        assertThat(statistics.getPrepareStatementCount() - start).isEqualTo(4);

        em.clear();
        var filter = new ProductFilter(marker, null, null);
        start = statistics.getPrepareStatementCount();
        var page = service.list(filter, 0, 10, "id", "asc");
        em.clear();
        assertThat(page.getContent()).extracting(p -> p.getCategory().getName())
                .containsExactlyElementsOf(names);
        assertThat(statistics.getPrepareStatementCount() - start).isOne();

        // Full page needs one extra count query, independent of the number of categories.
        start = statistics.getPrepareStatementCount();
        var full = service.list(filter, 0, 2, "id", "asc");
        assertThat(full.getTotalElements()).isEqualTo(3);
        assertThat(statistics.getPrepareStatementCount() - start).isEqualTo(2);

        em.clear();
        Product single = service.getById(lazy.getFirst().getId());
        em.clear();
        assertThat(single.getCategory().getName()).isEqualTo(names.getFirst());
    }
}
