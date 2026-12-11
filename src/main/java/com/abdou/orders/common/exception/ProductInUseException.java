package com.abdou.orders.common.exception;

/**
 * Suppression d'un produit déjà présent dans une commande. La clé étrangère
 * de order_items est en ON DELETE RESTRICT : l'historique des commandes doit
 * rester lisible, on refuse donc la suppression. Rendue en 409.
 */
public class ProductInUseException extends RuntimeException {

    public ProductInUseException(Long productId) {
        super(("Le produit %d ne peut pas être supprimé : il figure dans au moins une commande. "
                + "Mettre son stock à 0 pour le retirer de la vente.").formatted(productId));
    }
}
