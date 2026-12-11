package com.abdou.orders.order;

/**
 * Cycle de vie d'une commande.
 *
 * <p>Une commande naît en {@link #EN_ATTENTE}. Depuis cet état seulement,
 * elle peut être payée ou annulée : une commande {@link #PAYEE} ou déjà
 * {@link #ANNULEE} est un état final.
 */
public enum OrderStatus {

    /** Créée, stock déjà réservé, paiement en attente. */
    EN_ATTENTE,

    /** Paiement encaissé. */
    PAYEE,

    /** Annulée, stock remis en vente. */
    ANNULEE
}
