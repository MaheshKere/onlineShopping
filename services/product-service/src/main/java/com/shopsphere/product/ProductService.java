package com.shopsphere.product;

import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("postgres")
class ProductService {
    private final ProductRepository products;
    private final CategoryRepository categories;

    ProductService(ProductRepository products, CategoryRepository categories) {
        this.products = products;
        this.categories = categories;
    }

    @Transactional
    public Product create(Product product, Long categoryId) {
        if (categoryId != null) {
            product.assignCategory(categories.findById(categoryId).orElseThrow(UnknownCategoryException::new));
        }
        return products.save(product);
    }

    @Transactional(readOnly = true)
    public Page<Product> list(ProductFilter filter, int page, int size, String sort, String direction) {
        Sort.Direction order = Sort.Direction.fromString(direction);
        Sort ordering = sort.equals("id") ? Sort.by(order, "id") : Sort.by(order, sort, "id");
        return products.findAll(filter.specification(), PageRequest.of(page, size, ordering));
    }

    @Transactional(readOnly = true)
    public Product getById(long id) {
        return products.findById(id).orElseThrow(ProductNotFoundException::new);
    }
}
