package com.shopsphere.product;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@ActiveProfiles({"postgres", "migrate"})
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL",
        matches = "jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/catalog_lifecycle_test")
@Execution(ExecutionMode.SAME_THREAD)
class ProductCommitIT {
    private static final Logger log = LoggerFactory.getLogger(ProductCommitIT.class);

    private static void observe(HikariDataSource source, String phase, int active, int waiting) {
        var pool = source.getHikariPoolMXBean();
        log.info("Catalog pool {} active={} idle={} total={} waiting={}", phase,
                pool.getActiveConnections(), pool.getIdleConnections(), pool.getTotalConnections(),
                pool.getThreadsAwaitingConnection());
        assertThat(pool.getActiveConnections()).isEqualTo(active);
        assertThat(pool.getThreadsAwaitingConnection()).isEqualTo(waiting);
    }

    @Test
    void anotherTransactionSeesTheNewPriceOnlyAfterCommit(@Autowired EntityManager em,
            @Autowired PlatformTransactionManager manager, @Autowired JdbcTemplate jdbc,
            @Autowired HikariDataSource source, @Autowired ProductService service) {
        assertThat(jdbc.queryForObject("select current_database()", String.class)).isEqualTo("catalog_lifecycle_test");
        TransactionTemplate writer = new TransactionTemplate(manager);
        TransactionTemplate reader = new TransactionTemplate(manager);
        reader.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        reader.setReadOnly(true);
        System.out.println("##############################################33");

        Product product = new Product(UUID.randomUUID().toString(), "Commit test", BigDecimal.ONE, "INR");
        Long id = service.create(product, null).getId();
        assertThat(service.getById(id).getSku()).isEqualTo(product.getSku());
        observe(source, "after service calls", 0, 0);

        writer.executeWithoutResult(status -> {
            Product managed = em.find(Product.class, id);
            managed.changePrice(BigDecimal.TEN);
            em.flush();
            int writerPid = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
            observe(source, "flushed writer", 1, 0);
            BigDecimal visible = reader.execute(tx -> {
                assertThat(jdbc.queryForObject("select pg_backend_pid()", Integer.class)).isNotEqualTo(writerPid);
                observe(source, "independent reader", 2, 0);
                return em.find(Product.class, id).getPrice();
            });
            assertThat(visible).isEqualByComparingTo("1.00");
            observe(source, "resumed writer", 1, 0);
        });

        BigDecimal committed = reader.execute(tx -> em.find(Product.class, id).getPrice());
        assertThat(committed).isEqualByComparingTo("10.00");
        observe(source, "after commit and reread", 0, 0);
    }

    @Test
    void fifthBorrowTimesOutAndPoolRecovers(@Autowired HikariDataSource source,
                                            @Autowired JdbcTemplate jdbc) throws Exception {
        assertThat(jdbc.queryForObject("select current_database()", String.class)).isEqualTo("catalog_lifecycle_test");
        assertThat(source.getMaximumPoolSize()).isEqualTo(4);
        assertThat(source.getConnectionTimeout()).isEqualTo(3000);
        try (var worker = Executors.newSingleThreadExecutor();
             var first = source.getConnection(); var second = source.getConnection();
             var third = source.getConnection(); var fourth = source.getConnection()) {
            observe(source, "saturated", 4, 0);
            var fifth = worker.submit(() -> {
                long start = System.nanoTime();
                assertThatThrownBy(() -> {
                    try (var unexpected = source.getConnection()) {
                        throw new AssertionError("Unexpected fifth checkout");
                    }
                }).isInstanceOf(SQLTransientConnectionException.class);
                return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            });
            await().atMost(Duration.ofSeconds(2)).until(
                    () -> source.getHikariPoolMXBean().getThreadsAwaitingConnection() == 1);
            observe(source, "fifth waiting", 4, 1);
            long elapsed = fifth.get(6, TimeUnit.SECONDS);
            log.info("Catalog acquisition timeout after {} ms", elapsed);
            assertThat(elapsed).isGreaterThanOrEqualTo(source.getConnectionTimeout() - 100);
            observe(source, "after timeout", 4, 0);
        }
        assertThat(jdbc.queryForObject("select 1", Integer.class)).isOne();
        observe(source, "recovered", 0, 0);
    }
}
