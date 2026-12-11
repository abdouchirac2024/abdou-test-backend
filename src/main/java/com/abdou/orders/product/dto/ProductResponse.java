package com.abdou.orders.product.dto;

import com.abdou.orders.product.Product;

import java.math.BigDecimal;
import java.time.Instant;

/** Vue publique d'un produit. */
public record ProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer stock,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getStock(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }
}
