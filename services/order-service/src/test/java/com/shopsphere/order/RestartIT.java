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
@SpringBootTest
@ActiveProfiles("postgres")
class RestartIT {
    @Autowired JdbcTemplate db;

    @Test
    void replayAfterJvmRestart() {
        var row = db.queryForMap("SELECT * FROM orders WHERE fingerprint='1/2' AND state='PENDING' LIMIT 1");
        var service = new Orders(db, new Catalog("http://127.0.0.1:1"));
        var receipt = service.create((UUID) row.get("buyer"), (UUID) row.get("request_key"),
                new Orders.Purchase(1,2));
        assertThat(receipt.id()).isEqualTo(row.get("id"));
        assertThat(receipt.unitPrice()).isEqualByComparingTo("12.30");
    }
}
