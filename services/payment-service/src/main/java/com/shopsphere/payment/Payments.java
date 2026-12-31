package com.shopsphere.payment;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("postgres")
public class Payments {
    record Request(UUID orderId, BigDecimal amount, String currency) {}
    record Outcome(String status) {}

    private final JdbcTemplate db;
    private final Sandbox provider;

    Payments(JdbcTemplate db, Sandbox provider) {
        this.db = db;
        this.provider = provider;
    }

    @PostMapping("/sandbox/payments")
    public Outcome pay(@RequestBody Request request) {
        return submit(request, Sandbox.Mode.ACCEPT);
    }

    @Transactional(propagation = Propagation.NEVER)
    public Outcome submit(Request request, Sandbox.Mode mode) {
        if (request.orderId == null || request.amount == null || request.amount.signum() <= 0
                || request.amount.scale() > 2 || request.amount.compareTo(new BigDecimal("10000000000")) >= 0
                || request.currency == null || !request.currency.matches("[A-Z]{3}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        db.update("INSERT INTO attempts VALUES (?,?,?,'UNKNOWN') ON CONFLICT (order_id) DO NOTHING",
                request.orderId, request.amount, request.currency);
        var current = db.query("SELECT status FROM attempts WHERE order_id=? AND amount=? AND currency=?",
                rs -> {
                    if (!rs.next()) throw new ResponseStatusException(HttpStatus.CONFLICT);
                    return rs.getString(1);
                }, request.orderId, request.amount, request.currency);
        if (!"UNKNOWN".equals(current)) return new Outcome(current);
        try {
            return settle(request.orderId, provider.charge(request, mode));
        } catch (SocketTimeoutException lost) {
            return stored(request.orderId);
        }
    }

    @PostMapping("/sandbox/payments/{id}/reconcile")
    public Outcome reconcile(@PathVariable UUID id) {
        return settle(id, provider.status(id));
    }

    @PostMapping("/sandbox/payments/{id}/callbacks/{event}")
    @Transactional
    public Outcome callback(@PathVariable UUID id, @PathVariable UUID event) {
        // A callback is only a hint. Never accept a caller-supplied payment status.
        stored(id);
        db.update("INSERT INTO callbacks VALUES (?,?) ON CONFLICT (event_id) DO NOTHING", event, id);
        if (!id.equals(db.queryForObject("SELECT order_id FROM callbacks WHERE event_id=?", UUID.class, event)))
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        return reconcile(id);
    }

    private Outcome settle(UUID id, String result) {
        if (!"UNKNOWN".equals(result))
            db.update("UPDATE attempts SET status=? WHERE order_id=? AND status='UNKNOWN'", result, id);
        return stored(id);
    }

    private Outcome stored(UUID id) {
        return db.query("SELECT status FROM attempts WHERE order_id=?", rs -> {
            if (!rs.next()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            return new Outcome(rs.getString(1));
        }, id);
    }
}
