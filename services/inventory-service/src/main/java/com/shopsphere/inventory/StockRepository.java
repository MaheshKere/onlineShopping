package com.shopsphere.inventory;

import java.util.OptionalInt;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class StockRepository {
    private final JdbcTemplate jdbc;

    public StockRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Empty means unknown SKU. Zero means known and sold out. */
    public OptionalInt findAvailable(String sku) {
        if (sku == null || sku.isBlank() || !sku.equals(sku.trim())
                || sku.codePointCount(0, sku.length()) > 64) {
            throw new IllegalArgumentException("Expected an unpadded SKU of 1 to 64 characters");
        }
        return jdbc.query("SELECT available FROM stock WHERE sku = ?",
                rs -> rs.next() ? OptionalInt.of(rs.getInt(1)) : OptionalInt.empty(), sku);
    }
}
