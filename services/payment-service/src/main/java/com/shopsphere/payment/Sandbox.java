package com.shopsphere.payment;

import java.net.SocketTimeoutException;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres")
class Sandbox {
    enum Mode { ACCEPT, DECLINE, LOSE_RESPONSE }
    private final JdbcTemplate db;

    Sandbox(JdbcTemplate db) {
        this.db = db;
    }

    String charge(Payments.Request request, Mode mode) throws SocketTimeoutException {
        db.update("""
                INSERT INTO sandbox_charges VALUES (?,?,?,?)
                ON CONFLICT (order_id) DO NOTHING
                """, request.orderId(), request.amount(), request.currency(),
                mode == Mode.DECLINE ? "DECLINED" : "PAID");
        if (mode == Mode.LOSE_RESPONSE) throw new SocketTimeoutException("Sandbox response lost");
        return status(request.orderId());
    }

    String status(UUID orderId) {
        return db.query("SELECT result FROM sandbox_charges WHERE order_id=?",
                rs -> rs.next() ? rs.getString(1) : "UNKNOWN", orderId);
    }
}
