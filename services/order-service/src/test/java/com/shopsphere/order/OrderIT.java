package com.shopsphere.order;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="ORDER_DB_URL",
        matches="jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/order_lifecycle_test")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@SpringBootTest
@ActiveProfiles("postgres")
class OrderIT {
    @Autowired JdbcTemplate db;

    @Autowired Orders orders;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired org.flywaydb.core.Flyway flyway;
    static com.sun.net.httpserver.HttpServer server;
    static String url;
    static final UUID buyer = UUID.randomUUID();

    @org.springframework.test.context.DynamicPropertySource
    static void setup(org.springframework.test.context.DynamicPropertyRegistry registry) throws Exception {
        server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 16);
        server.createContext("/api/products/1", exchange -> {
            try (exchange) {
                byte[] body = """
                        {"id":1,"name":"Laptop","sku":"L","price":12.30,"currency":"INR","category":null}
                        """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type","application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort();
        registry.add("catalog.url", () -> url);
    }

    @org.junit.jupiter.api.AfterAll
    static void stop() { server.stop(0); }

    @Test
    void clientsAndHttpReplay() throws Exception {
        var legacy = new org.springframework.web.client.RestTemplate()
                .getForObject(url + "/api/products/1", Catalog.Product.class);
        assertThat(new Catalog(url).lookup(1)).isEqualTo(legacy);
        var key = UUID.randomUUID();
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/orders")
                .header("X-Buyer", buyer).header("Idempotency-Key", key).contentType("application/json")
                .content("{\"productId\":1,\"quantity\":2}");
        var first = mvc.perform(request).andReturn().getResponse();
        assertThat(first.getStatus()).isEqualTo(201);
        assertThat(mvc.perform(request).andReturn().getResponse().getContentAsString())
                .isEqualTo(first.getContentAsString());
        assertThatThrownBy(() -> orders.create(buyer, UUID.randomUUID(), new Orders.Purchase(2,1)))
                .hasMessageContaining("404");
        assertThatThrownBy(() -> orders.create(buyer, key, new Orders.Purchase(1,0)))
                .hasMessageContaining("400");
    }

    @Test
    void concurrentSubmissionsAndRecovery() throws Exception {
        var key = UUID.randomUUID();
        var item = new Orders.Purchase(1, 2);
        var peer = new Orders(db, new Catalog(url));
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            // Without a stable client key, a double click creates two purchases.
            var a = pool.submit(() -> { start.await(); return orders.create(buyer, UUID.randomUUID(), item); });
            var b = pool.submit(() -> { start.await(); return peer.create(buyer, UUID.randomUUID(), item); });
            assertThat(a.get().id()).isNotEqualTo(b.get().id());
            var x = pool.submit(() -> { start.await(); return orders.create(buyer, key, item); });
            var y = pool.submit(() -> { start.await(); return peer.create(buyer, key, item); });
            var original = x.get();
            assertThat(y.get()).isEqualTo(original);
            assertThat(orders.decide(original.id(), Orders.Decision.CONFIRMED)).isTrue();
            assertThat(peer.decide(original.id(), Orders.Decision.CANCELLED)).isFalse();
            var cold = new Orders(new JdbcTemplate(db.getDataSource()), new Catalog("http://127.0.0.1:1"));
            assertThat(cold.create(buyer,key,item)).isEqualTo(original);
            assertThatThrownBy(() -> cold.create(buyer,key,new Orders.Purchase(1,3))).hasMessageContaining("409");
            assertThat(peer.create(UUID.randomUUID(),key,item).id()).isNotEqualTo(original.id());
            new JdbcTemplate(flyway.getConfiguration().getDataSource())
                    .update("UPDATE orders SET created_at=now()-interval '25 hours' WHERE id=?", original.id());
            assertThatThrownBy(() -> cold.create(buyer,key,item)).hasMessageContaining("409");
        }
    }
}
