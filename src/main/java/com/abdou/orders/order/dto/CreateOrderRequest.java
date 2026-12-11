package com.abdou.orders.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Corps de POST /api/orders.
 *
 * <p>{@code @Valid} sur la liste propage la validation à chaque ligne :
 * sans lui, les contraintes de {@link OrderItemRequest} seraient ignorées.
 */
public record CreateOrderRequest(

        @NotEmpty(message = "La commande doit contenir au moins un produit")
        @Size(max = 100, message = "Une commande ne peut pas dépasser 100 lignes")
        @Valid
        List<OrderItemRequest> items
) {
}
