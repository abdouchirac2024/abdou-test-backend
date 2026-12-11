package com.abdou.orders.product;

import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;

/**
 * Critères de recherche combinables du catalogue. Chaque méthode renvoie
 * {@code null} quand le filtre n'est pas demandé : Spring Data ignore alors
 * la clause, ce qui évite d'écrire une requête différente par combinaison
 * de filtres.
 */
public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    /** Recherche partielle insensible à la casse, alignée sur l'index lower(name). */
    public static Specification<Product> nameContains(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String pattern = "%" + search.trim().toLowerCase() + "%";
        return (root, query, builder) -> builder.like(builder.lower(root.get("name")), pattern);
    }

    public static Specification<Product> priceAtLeast(BigDecimal minPrice) {
        if (minPrice == null) {
            return null;
        }
        return (root, query, builder) -> builder.greaterThanOrEqualTo(root.get("price"), minPrice);
    }

    public static Specification<Product> priceAtMost(BigDecimal maxPrice) {
        if (maxPrice == null) {
            return null;
        }
        return (root, query, builder) -> builder.lessThanOrEqualTo(root.get("price"), maxPrice);
    }
}
