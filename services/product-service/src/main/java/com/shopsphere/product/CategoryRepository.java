package com.shopsphere.product;

import org.springframework.data.repository.Repository;

import java.util.Optional;

interface CategoryRepository extends Repository<Category, Long> {
    Optional<Category> findById(Long id);
}
