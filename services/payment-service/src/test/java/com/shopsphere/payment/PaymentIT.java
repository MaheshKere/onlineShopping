package com.shopsphere.payment;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="PAYMENT_DB_URL",
        matches="jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/payment_lifecycle_test")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@SpringBootTest
@ActiveProfiles("postgres")
class PaymentIT {
    @Autowired JdbcTemplate db;

    @Autowired Payments payments;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;

    private Payments.Request request() {
        return new Payments.Request(UUID.randomUUID(), new java.math.BigDecimal("24.60"), "INR");
    }

    @Test
    void concurrentRetry() throws Exception {
        var r = request();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CyclicBarrier(2);
            Callable<Payments.Outcome> send = () -> { gate.await(); return payments.pay(r); };
            var first = pool.submit(send);
            var second = pool.submit(send);
            assertThat(first.get().status()).isEqualTo("PAID");
            assertThat(second.get()).isEqualTo(first.get());
        }
        assertThat(db.queryForObject("SELECT count(*) FROM sandbox_charges WHERE order_id=?",
                Integer.class, r.orderId())).isOne();
        assertThatThrownBy(() -> payments.pay(new Payments.Request(r.orderId(), r.amount(), "USD")))
                .hasMessageContaining("409");
    }

    @Test
    void responseLostAndRecovered() {
        var r = request();
        assertThat(payments.submit(r, Sandbox.Mode.LOSE_RESPONSE).status()).isEqualTo("UNKNOWN");
        assertThat(new Sandbox(db).status(r.orderId())).isEqualTo("PAID");
        assertThat(payments.reconcile(r.orderId()).status()).isEqualTo("PAID");
        assertThat(payments.pay(r).status()).isEqualTo("PAID");
        var declined = request();
        assertThat(payments.submit(declined, Sandbox.Mode.DECLINE).status()).isEqualTo("DECLINED");
        assertThat(payments.pay(declined).status()).isEqualTo("DECLINED");
    }

    @Test
    void duplicateCallback() throws Exception {
        var r = request();
        payments.submit(r, Sandbox.Mode.LOSE_RESPONSE);
        var event = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post("/sandbox/payments/{id}/callbacks/{event}", r.orderId(), event))
                    .andReturn().getResponse();
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString()).contains("PAID");
        }
        assertThat(db.queryForObject("SELECT count(*) FROM callbacks WHERE event_id=?", Integer.class, event)).isOne();
    }
}
