package com.abdou.orders.auth;

import com.abdou.orders.common.exception.TooManyAttemptsException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Limitation des tentatives d'authentification")
class AuthAttemptLimiterTest {

    @Test
    @DisplayName("laisse passer les tentatives jusqu'au quota")
    void laisse_passer_jusqu_au_quota() {
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(3, 900);

        assertThatCode(() -> {
            limiter.record("10.0.0.1");
            limiter.record("10.0.0.1");
            limiter.record("10.0.0.1");
        }).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("refuse la tentative qui dépasse le quota")
    void refuse_au_dela_du_quota() {
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(3, 900);
        for (int i = 0; i < 3; i++) {
            limiter.record("10.0.0.1");
        }

        assertThatThrownBy(() -> limiter.record("10.0.0.1"))
                .isInstanceOf(TooManyAttemptsException.class)
                .hasMessageContaining("Réessayez dans");
    }

    @Test
    @DisplayName("annonce un délai d'attente exploitable")
    void annonce_un_delai() {
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(1, 900);
        limiter.record("10.0.0.1");

        assertThatThrownBy(() -> limiter.record("10.0.0.1"))
                .isInstanceOfSatisfying(TooManyAttemptsException.class, ex ->
                        assertThat(ex.getRetryAfterSeconds()).isBetween(1L, 900L));
    }

    @Test
    @DisplayName("annonce le délai en minutes quand il dépasse une minute")
    void annonce_le_delai_en_minutes() {
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(1, 900);
        limiter.record("10.0.0.1");

        assertThatThrownBy(() -> limiter.record("10.0.0.1"))
                .hasMessageContaining("minutes")
                .hasMessageNotContaining("secondes");
    }

    @Test
    @DisplayName("compte chaque origine séparément")
    void compte_par_origine() {
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(2, 900);
        limiter.record("10.0.0.1");
        limiter.record("10.0.0.1");

        // Une autre adresse ne doit pas payer pour la première.
        assertThatCode(() -> limiter.record("10.0.0.2")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("une connexion réussie remet le compteur à zéro")
    void le_succes_remet_a_zero() {
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(2, 900);
        limiter.record("10.0.0.1");
        limiter.record("10.0.0.1");

        limiter.reset("10.0.0.1");

        assertThatCode(() -> {
            limiter.record("10.0.0.1");
            limiter.record("10.0.0.1");
        }).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("rouvre une fenêtre une fois l'ancienne expirée")
    void la_fenetre_expire() throws InterruptedException {
        // Fenêtre d'une seconde pour ne pas allonger la suite de tests.
        AuthAttemptLimiter limiter = new AuthAttemptLimiter(1, 1);
        limiter.record("10.0.0.1");

        Thread.sleep(1100);

        assertThatCode(() -> limiter.record("10.0.0.1")).doesNotThrowAnyException();
    }
}
