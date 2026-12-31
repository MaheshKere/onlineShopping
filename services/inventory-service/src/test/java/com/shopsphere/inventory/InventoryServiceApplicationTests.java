package com.shopsphere.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
class InventoryServiceApplicationTests {
    @Test
    void startsIndependentlyWithoutStorage(ConfigurableApplicationContext context) {
        assertThat(context.isActive()).isTrue();
        assertThat(context.getEnvironment().getProperty("spring.application.name")).isEqualTo("inventory-service");
        assertThat(context.getBeansOfType(DataSource.class)).isEmpty();
    }
}
