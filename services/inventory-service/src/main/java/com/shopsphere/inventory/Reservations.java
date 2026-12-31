package com.shopsphere.inventory;

import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("postgres")
public class Reservations {
    private final JdbcTemplate db;

    Reservations(JdbcTemplate db) {
        this.db = db;
    }

    @Transactional(timeout = 10)
    public boolean reserve(UUID id, String sku, int quantity) {
        if (id == null || sku == null || sku.isBlank() || quantity < 1)
            throw new IllegalArgumentException("Invalid reservation");
        int changed = db.update("""
                UPDATE stock SET available = available - ?, version = version + 1
                WHERE sku = ? AND available >= ?
                """, quantity, sku, quantity);
        if (changed == 0) return false;
        db.update("INSERT INTO holds VALUES (?, ?, ?, clock_timestamp() + interval '10 minutes')",
                id, sku, quantity);
        return true;
    }

    @Transactional(timeout = 10)
    public int expireBatch() {
        return db.update("""
                WITH expired AS (
                    DELETE FROM holds WHERE id IN (
                        SELECT id FROM holds WHERE expires_at <= now()
                        ORDER BY expires_at, id LIMIT 100 FOR UPDATE SKIP LOCKED
                    ) RETURNING sku, quantity
                ), released AS (
                    SELECT sku, sum(quantity) AS units FROM expired GROUP BY sku
                )
                UPDATE stock SET available = available + released.units, version = version + 1
                FROM released WHERE stock.sku = released.sku
                """);
    }
}
