package com.shopsphere.inventory;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "INVENTORY_DB_URL",
        matches = "jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/inventory_lifecycle_test")
class StockRepositoryIT {
    @Test
    void distinguishesStockFromMissingSku(@Autowired StockRepository stock, @Autowired Flyway flyway,
                                          @Autowired JdbcTemplate app) {
        var owner = new JdbcTemplate(flyway.getConfiguration().getDataSource());
        String insert = "INSERT INTO stock (sku, available) VALUES (?, ?)";
        String longest = "A".repeat(64);
        owner.update(insert, longest, 7);
        owner.update(insert, "EMPTY", 0);
        assertThat(stock.findAvailable(longest)).hasValue(7);
        assertThat(stock.findAvailable("EMPTY")).hasValue(0);
        assertThat(stock.findAvailable("empty")).isEmpty();
        assertThat(stock.findAvailable("' OR true --")).isEmpty();
        assertThat(app.queryForObject("SELECT has_table_privilege(current_user, 'stock', 'DELETE')",
                Boolean.class)).isFalse();
        assertThatThrownBy(() -> owner.update(insert, longest, 1)).isInstanceOf(DuplicateKeyException.class);
        assertThatThrownBy(() -> owner.update(insert, "BAD", -1)).isInstanceOf(DataIntegrityViolationException.class);
        for (String invalid : new String[]{null, " ", " PAD", longest + "A"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> stock.findAvailable(invalid));
            assertThatThrownBy(() -> owner.update(insert, invalid, 1))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
