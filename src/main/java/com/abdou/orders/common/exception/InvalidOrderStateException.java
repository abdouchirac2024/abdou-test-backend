package com.abdou.orders.common.exception;

/**
 * Transition de statut interdite, par exemple annuler une commande déjà payée.
 * Rendue en 409 : la requête est bien formée, c'est l'état de la ressource
 * qui la rend impossible.
 */
public class InvalidOrderStateException extends RuntimeException {

    public InvalidOrderStateException(String message) {
        super(message);
    }
}
