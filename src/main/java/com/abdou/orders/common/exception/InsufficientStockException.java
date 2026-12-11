package com.abdou.orders.common.exception;

/**
 * Levée dès qu'un produit de la commande manque de stock. Comme la création
 * de commande est transactionnelle, cette exception annule toute la commande,
 * pas seulement la ligne fautive. Rendue en 409.
 */
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String productName, int requested, int available) {
        super("Stock insuffisant pour '%s' : demandé %d, disponible %d"
                .formatted(productName, requested, available));
    }
}
