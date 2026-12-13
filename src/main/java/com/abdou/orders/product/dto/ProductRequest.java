package com.abdou.orders.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Corps de création et de modification d'un produit (réservé à l'ADMIN). */
public record ProductRequest(

        @Schema(example = "Clavier mécanique")
        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 180, message = "Le nom ne doit pas dépasser 180 caractères")
        String name,

        @Schema(example = "Clavier 87 touches, switches bleus")
        @Size(max = 2000, message = "La description ne doit pas dépasser 2000 caractères")
        String description,

        @Schema(example = "39000", description = "Montant en francs CFA (XAF)")
        @NotNull(message = "Le prix est obligatoire")
        @DecimalMin(value = "0.0", message = "Le prix ne peut pas être négatif")
        // Borne le format sur celui de la colonne NUMERIC(12,2) : sans cela,
        // la base rejetterait la valeur avec une erreur technique illisible.
        //
        // Deux décimales restent acceptées bien que le FCFA n'en utilise pas :
        // la contrainte décrit la colonne, pas la devise. Si l'application
        // passait un jour à une monnaie décimale, rien ne serait à migrer.
        @Digits(integer = 10, fraction = 2, message = "Le prix doit avoir au plus 2 décimales")
        BigDecimal price,

        @Schema(example = "25")
        @NotNull(message = "Le stock est obligatoire")
        @Min(value = 0, message = "Le stock ne peut pas être négatif")
        Integer stock
) {
}
