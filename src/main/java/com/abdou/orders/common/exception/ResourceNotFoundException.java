package com.abdou.orders.common.exception;

/** Ressource inexistante, ou volontairement masquée à l'appelant. Rendue en 404. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    /** Raccourci : {@code new ResourceNotFoundException("Produit", 42L)}. */
    public ResourceNotFoundException(String resource, Object id) {
        super("%s introuvable : %s".formatted(resource, id));
    }
}
