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
        super("Trop de tentatives. Réessayez dans " + humanDelay(retryAfterSeconds) + ".");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /**
     * Délai lisible par un humain. « Réessayez dans 811 secondes » oblige le
     * lecteur à faire la division lui-même ; l'en-tête {@code Retry-After},
     * lui, garde bien la valeur en secondes, qui est ce qu'attend un client
     * automatique.
     */
    private static String humanDelay(long seconds) {
        if (seconds < 60) {
            return seconds + (seconds > 1 ? " secondes" : " seconde");
        }
        // Arrondi au supérieur : annoncer 13 minutes pour 13 min 30 ferait
        // revenir l'utilisateur trop tôt, pour se faire refuser à nouveau.
        long minutes = (seconds + 59) / 60;
        return minutes + (minutes > 1 ? " minutes" : " minute");
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
