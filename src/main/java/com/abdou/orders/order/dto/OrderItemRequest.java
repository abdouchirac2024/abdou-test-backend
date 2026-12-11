package com.abdou.orders.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Une ligne demandée : quel produit, en quelle quantité. */
public record OrderItemRequest(

        @Schema(example = "1")
        @NotNull(message = "L'identifiant du produit est obligatoire")
        Long productId,

        @Schema(example = "2")
        @NotNull(message = "La quantité est obligatoire")
        @Min(value = 1, message = "La quantité doit être d'au moins 1")
        Integer quantity
) {
}
