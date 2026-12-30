package com.shopsphere.product;

import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface ProductRepository extends Repository<Product, Long> {
    <S extends Product> S save(S product);

    Optional<Product> findById(Long id);

    Optional<Product> findBySku(String sku);
}
