package com.shopsphere.product;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

// This connectivity check can run before Flyway on a fresh database.
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=none")
@ActiveProfiles("dev")
@EnabledIfEnvironmentVariable(named = "CATALOG_DB_PASSWORD", matches = ".+")
class CatalogDatabaseTests {

    @Test
    void connectsAsRestrictedCatalogRole(@Autowired JdbcTemplate jdbc) {
        var identity = jdbc.queryForMap("""
                SELECT current_database() AS db, current_user AS username,
                       rolsuper, rolcreatedb, rolcreaterole,
                       has_database_privilege('postgres', 'CONNECT') AS maintenance_access
                FROM pg_roles WHERE rolname = current_user
                """);

        assertThat(identity).containsEntry("db", "catalog")
                .containsEntry("username", "catalog_app")
                .containsEntry("rolsuper", false)
                .containsEntry("rolcreatedb", false)
                .containsEntry("rolcreaterole", false)
                .containsEntry("maintenance_access", false);
    }
}
