package com.shopsphere.inventory;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="INVENTORY_DB_URL", matches="jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/inventory_lifecycle_test")
@ActiveProfiles("postgres")
class InventoryIT {
    @Autowired JdbcTemplate db;

    @Autowired Reservations holds;
    @Autowired StockRepository stock;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;
    @Autowired org.flywaydb.core.Flyway flyway;

    private JdbcTemplate owner() {
        return new JdbcTemplate(flyway.getConfiguration().getDataSource());
    }

    private void seed(String sku, int n) {
        owner().update("INSERT INTO stock(sku,available) VALUES (?,?)", sku, n);
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private int race(String sku, Object[] monitors, boolean versioned) throws Exception {
        seed(sku, 1);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = new ArrayList<Future<Integer>>();
            for (Object monitor : monitors) {
                results.add(pool.submit(() -> {
                    synchronized (monitor) {
                        return tx.execute(status -> {
                            var row = db.queryForMap("SELECT available, version FROM stock WHERE sku=?", sku);
                            if (monitors[0] != monitors[1]) meet(barrier);
                            int before = (int) row.get("available");
                            if (before == 0) return 0;
                            if (versioned)
                                return db.update("UPDATE stock SET available=?, version=version+1 WHERE sku=? AND version=?",
                                        before - 1, sku, row.get("version"));
                            return db.update("UPDATE stock SET available=? WHERE sku=?", before - 1, sku);
                        });
                    }
                }));
            }
            return results.get(0).get(10, TimeUnit.SECONDS) + results.get(1).get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void staleWritesAndVersionChecks() throws Exception {
        Object a = new Object(), b = new Object();
        assertThat(race("shared", new Object[]{a,a}, false)).isOne();
        assertThat(race("separate", new Object[]{a,b}, false)).isEqualTo(2);
        assertThat(stock.findAvailable("separate")).hasValue(0);
        assertThat(race("version", new Object[]{a,b}, true)).isOne();
    }

    private String lockPair(String first, String second, CyclicBarrier barrier) {
        try {
            return tx.execute(status -> {
                db.execute("SET LOCAL lock_timeout = '5s'");
                String sql = "SELECT available FROM stock WHERE sku=? FOR UPDATE";
                db.queryForObject(sql, Integer.class, first);
                meet(barrier);
                db.queryForObject(sql, Integer.class, second);
                return "committed";
            });
        } catch (org.springframework.dao.DataAccessException ex) {
            return ((java.sql.SQLException) ex.getMostSpecificCause()).getSQLState();
        }
    }

    @Test
    void oppositeLockOrder() throws Exception {
        seed("A", 1);
        seed("B", 1);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> lockPair("A","B",barrier));
            var b = pool.submit(() -> lockPair("B","A",barrier));
            assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder("40P01","committed");
        }
    }

    @Test
    void hundredUnprotectedBuyersAllReportSuccess() throws Exception {
        seed("STALE", 1);
        var gate = new CyclicBarrier(100);
        try (var pool = Executors.newFixedThreadPool(100)) {
            var attempts = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 100; i++) {
                attempts.add(pool.submit(() -> {
                    int available = stock.findAvailable("STALE").orElseThrow();
                    meet(gate);
                    return db.update("UPDATE stock SET available=? WHERE sku='STALE'", available - 1);
                }));
            }
            for (var attempt : attempts) assertThat(attempt.get(15, TimeUnit.SECONDS)).isOne();
            assertThat(stock.findAvailable("STALE")).hasValue(0);
        }
    }

    @Test
    void hundredBuyersAndExpiry() throws Exception {
        seed("LAST", 1);
        try (var pool = Executors.newFixedThreadPool(12)) {
            var attempts = new ArrayList<Future<Boolean>>();
            for (int i = 0; i < 100; i++)
                attempts.add(pool.submit(() -> holds.reserve(UUID.randomUUID(), "LAST", 1)));
            int won = 0;
            for (var attempt : attempts) if (attempt.get(15, TimeUnit.SECONDS)) won++;
            assertThat(won).isOne();
        }
        assertThat(stock.findAvailable("LAST")).hasValue(0);
        assertThat(holds.expireBatch()).isZero();
        owner().update("UPDATE holds SET expires_at=now() - interval '1 second' WHERE sku='LAST'");
        assertThat(holds.expireBatch()).isOne();
        assertThat(holds.expireBatch()).isZero();
        assertThat(stock.findAvailable("LAST")).hasValue(1);
    }
}
