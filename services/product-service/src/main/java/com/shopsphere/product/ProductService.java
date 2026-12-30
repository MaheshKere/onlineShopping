package com.shopsphere.product;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("postgres")
class ProductService {
    private final ProductRepository products;

    ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional
    public Product create(Product product) {
        return products.save(product);
    }

    @Transactional(readOnly = true)
    public Product getById(long id) {
        return products.findById(id).orElseThrow(ProductNotFoundException::new);
    }
}
