package com.shopsphere.product;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
class ProductServiceApplicationTests {

    @Test
    void startsCatalog(ConfigurableApplicationContext context) {
        assertThat(context.isActive()).isTrue();
        assertThat(context.getBeansOfType(DataSource.class)).isEmpty();
        assertThat(context.getBeansOfType(ProductServiceApplication.class)).hasSize(1);
    }
}
