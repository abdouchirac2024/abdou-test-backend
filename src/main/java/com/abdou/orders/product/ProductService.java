package com.abdou.orders.product;

import com.abdou.orders.common.exception.ProductInUseException;
import com.abdou.orders.common.exception.ResourceNotFoundException;
import com.abdou.orders.product.dto.ProductRequest;
import org.springframework.dao.DataIntegrityViolationException;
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

    @Transactional
    public Product create(ProductRequest request) {
        return productRepository.save(new Product(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.price(),
                request.stock()));
    }

    /**
     * Modification complète du produit. L'entité est chargée puis modifiée :
     * comme elle reste attachée à la transaction, Hibernate écrit l'UPDATE à
     * la validation, sans appel explicite à save().
     */
    @Transactional
    public Product update(Long id, ProductRequest request) {
        Product product = getById(id);
        product.update(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.price(),
                request.stock());
        return product;
    }

    @Transactional
    public void delete(Long id) {
        Product product = getById(id);
        try {
            productRepository.delete(product);
            // Sans ce flush, la violation de clé étrangère ne surviendrait
            // qu'a la validation de la transaction, hors de ce bloc catch.
            productRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ProductInUseException(id);
        }
    }

    /** Une description vide est stockée à null plutôt qu'en chaîne vide. */
    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.trim();
    }
}
