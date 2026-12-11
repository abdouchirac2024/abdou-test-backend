package com.abdou.orders.product;

import com.abdou.orders.common.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /**
     * Catalogue public : recherche par nom et bornes de prix, toutes
     * facultatives et combinables. La pagination est imposée par le
     * {@code Pageable} du contrôleur, jamais par le client seul.
     */
    @Transactional(readOnly = true)
    public Page<Product> search(String search, BigDecimal minPrice, BigDecimal maxPrice, Pageable pageable) {
        Specification<Product> specification = Specification.allOf(
                ProductSpecifications.nameContains(search),
                ProductSpecifications.priceAtLeast(minPrice),
                ProductSpecifications.priceAtMost(maxPrice));

        return productRepository.findAll(specification, pageable);
    }

    @Transactional(readOnly = true)
    public Product getById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produit", id));
    }
}
