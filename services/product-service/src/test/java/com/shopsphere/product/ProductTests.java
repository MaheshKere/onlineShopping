package com.shopsphere.product;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ProductTests {
    @Test
    void rejectedPriceChangeLeavesOriginalPriceIntact() {
        Product product = new Product("SKU", "Sample", BigDecimal.ONE, "INR");
        assertThatIllegalArgumentException().isThrownBy(() -> product.changePrice(new BigDecimal("1.005")));
        assertThat(product.getPrice()).isEqualTo(new BigDecimal("1.00"));
    }

    @Test
    void allowsZeroAndNormalizesTrailingZeros() {
        Product product = new Product("SKU", "Sample", new BigDecimal("0.000"), "INR");
        assertThat(product.getId()).isNull();
        assertThat(product.getPrice()).isEqualTo(new BigDecimal("0.00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1.005", "10000000000"})
    void rejectsInvalidPrice(String amount) {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new Product("SKU", "Sample", new BigDecimal(amount), "INR"));
    }

    @Test
    void rejectsInvalidListingFields() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Product(" X", "Item", BigDecimal.ONE, "INR"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Product("X", " ", BigDecimal.ONE, "INR"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Product("X", "Item", BigDecimal.ONE, "inr"));
    }
}
