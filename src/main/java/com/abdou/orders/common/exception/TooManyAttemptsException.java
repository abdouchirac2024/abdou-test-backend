package com.abdou.orders.common.exception;

/**
 * Trop de tentatives depuis la même origine. Rendue en 429.
 *
 * <p>Porte le délai d'attente afin que le gestionnaire d'erreurs puisse
 * renseigner l'en-tête HTTP {@code Retry-After} : un client correct saura
 * quand réessayer plutôt que de marteler l'API.
 */
public class TooManyAttemptsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyAttemptsException(long retryAfterSeconds) {
        super("Trop de tentatives. Réessayez dans %d seconde%s."
                .formatted(retryAfterSeconds, retryAfterSeconds > 1 ? "s" : ""));
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
