package com.abdou.orders.auth;

import com.abdou.orders.common.exception.TooManyAttemptsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limite le nombre de tentatives d'authentification par origine.
 *
 * <p>Sans cela, rien n'empêche d'essayer des milliers de mots de passe sur
 * {@code /api/auth/login} : BCrypt ralentit chaque essai, mais pas une
 * attaque menée en parallèle sur la durée.
 *
 * <p><b>Pourquoi limiter l'origine et non le compte.</b> Verrouiller un
 * compte après N échecs transforme l'attaque en déni de service : il
 * suffirait de saisir volontairement de mauvais mots de passe sur l'adresse
 * d'un client pour l'empêcher de se connecter. On compte donc par origine,
 * et une connexion réussie remet le compteur à zéro.
 *
 * <p><b>Limite connue.</b> Le compteur vit en mémoire, dans cette instance.
 * Avec plusieurs instances de l'API, chacune aurait le sien et la limite
 * réelle serait multipliée d'autant ; il faudrait alors un stockage partagé
 * (Redis) ou une limitation au niveau de la passerelle. Pour un service
 * unique, c'est suffisant et sans dépendance supplémentaire.
 */
@Component
public class AuthAttemptLimiter {

    /** Au-delà, on purge les entrées expirées pour borner la mémoire. */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final int maxAttempts;
    private final Duration window;

    public AuthAttemptLimiter(@Value("${app.rate-limit.max-attempts:10}") int maxAttempts,
                              @Value("${app.rate-limit.window-seconds:900}") long windowSeconds) {
        this.maxAttempts = maxAttempts;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    /**
     * Enregistre une tentative et refuse si le quota est dépassé.
     *
     * @param key origine de l'appel, typiquement son adresse IP
     * @throws TooManyAttemptsException quand le quota de la fenêtre est atteint
     */
    public void record(String key) {
        Instant now = Instant.now();

        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.values().removeIf(entry -> entry.hasExpired(now));
        }

        // compute() est atomique sur la clé : deux requêtes simultanées de la
        // même origine ne peuvent pas lire puis écrire un compteur périmé.
        Window current = windows.compute(key, (ignored, existing) ->
                existing == null || existing.hasExpired(now) ? new Window(now) : existing);

        if (current.count.incrementAndGet() > maxAttempts) {
            throw new TooManyAttemptsException(current.secondsUntilReset(now));
        }
    }

    /** Appelée après une authentification réussie : l'origine repart à zéro. */
    public void reset(String key) {
        windows.remove(key);
    }

    /** Fenêtre de comptage ouverte à un instant donné. */
    private final class Window {
        private final Instant openedAt;
        private final AtomicInteger count = new AtomicInteger();

        private Window(Instant openedAt) {
            this.openedAt = openedAt;
        }

        private boolean hasExpired(Instant now) {
            return openedAt.plus(window).isBefore(now);
        }

        private long secondsUntilReset(Instant now) {
            long remaining = Duration.between(now, openedAt.plus(window)).getSeconds();
            // Au moins 1 : annoncer « réessayez dans 0 seconde » n'aide personne.
            return Math.max(remaining, 1);
        }
    }
}
