package com.shopsphere.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "products", schema = "public")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    void assignCategory(Category category) {
        this.category = category;
    }

    public Category getCategory() { return category; }

    protected Product() {
        // Hibernate populates fields directly when loading a row.
    }

    public Product(String sku, String name, BigDecimal price, String currency) {
        if (sku == null || sku.isBlank() || !sku.equals(sku.strip()) || sku.codePointCount(0, sku.length()) > 64) {
            throw new IllegalArgumentException("SKU must contain 1 to 64 characters without surrounding whitespace");
        }
        if (name == null || name.isBlank() || name.codePointCount(0, name.length()) > 200) {
            throw new IllegalArgumentException("Name must contain 1 to 200 characters");
        }
        if (currency == null || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Currency must contain three uppercase letters");
        }
        this.sku = sku;
        this.name = name;
        this.price = validatedPrice(price);
        this.currency = currency;
    }

    public void changePrice(BigDecimal newPrice) {
        this.price = validatedPrice(newPrice);
    }

    private static BigDecimal validatedPrice(BigDecimal price) {
        if (price == null || price.signum() < 0 || price.compareTo(new BigDecimal("9999999999.99")) > 0
                || price.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Price must be between 0 and 9999999999.99 with no fractional cents");
        }
        return price.setScale(2, RoundingMode.UNNECESSARY);
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public String getCurrency() { return currency; }
}
