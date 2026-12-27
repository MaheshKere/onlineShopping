package com.shopsphere.product;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles({"postgres", "migrate"})
@EnabledIfEnvironmentVariable(named = "CATALOG_MIGRATION_PASSWORD", matches = ".+")
class ProductMigrationTests {

    private static final String INSERT = """
            INSERT INTO products (sku, name, price, currency) VALUES (?, 'Test item', ?, 'INR')
            """;

    @Test
    void schemaIsCurrentAndRestricted(@Autowired Flyway flyway, @Autowired JdbcTemplate jdbc) {
        flyway.validate();
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(jdbc.queryForObject("""
                SELECT current_user = 'catalog_app'
                    AND NOT has_schema_privilege('public', 'CREATE')
                    AND NOT has_table_privilege('flyway_schema_history', 'UPDATE')
                    AND has_table_privilege('products', 'SELECT')
                """, Boolean.class)).isTrue();
    }

    @Test
    @Transactional
    void acceptsZeroAndRejectsDuplicateSku(@Autowired JdbcTemplate jdbc) {
        String sku = UUID.randomUUID().toString();
        assertThat(jdbc.update(INSERT, sku, BigDecimal.ZERO)).isOne();
        assertThatThrownBy(() -> jdbc.update(INSERT, sku, BigDecimal.ONE))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "0.001"})
    @Transactional
    void rejectsInvalidPrice(String price, @Autowired JdbcTemplate jdbc) {
        assertThatThrownBy(() -> jdbc.update(INSERT, UUID.randomUUID().toString(), new BigDecimal(price)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
