package com.abdou.orders.product;

import com.abdou.orders.common.exception.ProductInUseException;
import com.abdou.orders.common.exception.ResourceNotFoundException;
import com.abdou.orders.product.dto.ProductRequest;
import com.abdou.orders.product.dto.ProductResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Logique métier des produits.
 *
 * <p>Comme {@code OrderService}, ce service ne renvoie que des DTO. L'entité
 * {@link Product} ne franchit jamais la frontière du paquet : le contrôleur
 * ne peut donc pas la sérialiser par inadvertance, et un futur champ ajouté
 * à l'entité n'apparaît pas tout seul dans la réponse de l'API.
 *
 * <p>La conversion a lieu pendant que la transaction est ouverte, ce qui
 * reste valable si des relations LAZY étaient ajoutées plus tard —
 * {@code open-in-view} est désactivé.
 */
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
    public Page<ProductResponse> search(String search, BigDecimal minPrice, BigDecimal maxPrice,
                                        Pageable pageable) {
        Specification<Product> specification = Specification.allOf(
                ProductSpecifications.nameContains(search),
                ProductSpecifications.priceAtLeast(minPrice),
                ProductSpecifications.priceAtMost(maxPrice));

        return productRepository.findAll(specification, pageable).map(ProductResponse::from);
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        return ProductResponse.from(findEntity(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        Product product = productRepository.save(new Product(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.price(),
                request.stock()));

        return ProductResponse.from(product);
    }

    /**
     * Modification complète du produit. L'entité est chargée puis modifiée :
     * comme elle reste attachée à la transaction, Hibernate écrit l'UPDATE à
     * la validation, sans appel explicite à save().
     */
    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = findEntity(id);
        product.update(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.price(),
                request.stock());

        return ProductResponse.from(product);
    }

    @Transactional
    public void delete(Long id) {
        Product product = findEntity(id);
        try {
            productRepository.delete(product);
            // Sans ce flush, la violation de clé étrangère ne surviendrait
            // qu'à la validation de la transaction, hors de ce bloc catch.
            productRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ProductInUseException(id);
        }
    }

    /**
     * Chargement de l'entité, réservé à l'intérieur du service : les méthodes
     * publiques convertissent systématiquement en DTO avant de rendre la main.
     */
    private Product findEntity(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produit", id));
    }

    /** Une description vide est stockée à null plutôt qu'en chaîne vide. */
    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.trim();
    }
}
