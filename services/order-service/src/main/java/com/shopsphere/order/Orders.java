package com.shopsphere.order;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("postgres")
class Orders {
    record Purchase(long productId, int quantity) {}
    record Receipt(UUID id, String sku, int quantity, BigDecimal unitPrice, String currency, String state) {}
    enum Decision { CONFIRMED, CANCELLED }

    private final JdbcTemplate db;
    private final Catalog catalog;

    Orders(JdbcTemplate db, Catalog catalog) {
        this.db = db;
        this.catalog = catalog;
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    Receipt create(@RequestHeader("X-Buyer") UUID buyer, @RequestHeader("Idempotency-Key") UUID key,
                   @RequestBody Purchase request) {
        if (request.productId <= 0 || request.quantity < 1 || request.quantity > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String fingerprint = request.productId + "/" + request.quantity;
        var existing = replay(buyer, key, fingerprint);
        if (existing != null) return existing;

        // No transaction or pool connection held across the HTTP request.
        var p = catalog.lookup(request.productId);
        db.update("""
                INSERT INTO orders(id,buyer,request_key,fingerprint,sku,quantity,price,currency)
                VALUES (?,?,?,?,?,?,?,?) ON CONFLICT (buyer,request_key) DO NOTHING
                """, UUID.randomUUID(), buyer, key, fingerprint, p.sku(), request.quantity, p.price(), p.currency());
        return replay(buyer, key, fingerprint);
    }

    private Receipt replay(UUID buyer, UUID key, String fingerprint) {
        return db.query("""
                SELECT *, created_at < now() - interval '24 hours' AS expired
                FROM orders WHERE buyer=? AND request_key=?
                """, rs -> {
            if (!rs.next()) return null;
            if (!fingerprint.equals(rs.getString("fingerprint")) || rs.getBoolean("expired"))
                throw new ResponseStatusException(HttpStatus.CONFLICT);
            // The original creation response stays pending even after a transition.
            return new Receipt(rs.getObject("id", UUID.class), rs.getString("sku"),
                    rs.getInt("quantity"), rs.getBigDecimal("price"), rs.getString("currency"), "PENDING");
        }, buyer, key);
    }

    boolean decide(UUID id, Decision decision) {
        return db.update("UPDATE orders SET state=? WHERE id=? AND state='PENDING'",
                decision.name(), id) == 1;
    }
}
