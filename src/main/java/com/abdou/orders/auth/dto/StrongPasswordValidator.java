package com.abdou.orders.auth.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Set;

/**
 * Deux règles, volontairement simples et explicables.
 *
 * <p>La longueur minimale ne suffit pas : « motdepasse » fait dix caractères
 * et figure en tête des listes utilisées par les attaquants. Imposer en
 * revanche majuscules, chiffres et symboles pousse surtout à écrire
 * « Password1! », qui n'est pas plus résistant. On écarte donc le pire —
 * les mots de passe les plus courants et ceux dérivés de l'email — plutôt
 * que d'imposer une recette.
 *
 * <p>En production, cette liste serait remplacée par un vrai corpus de mots
 * de passe compromis (type Have I Been Pwned), interrogé par préfixe de
 * hash pour ne jamais transmettre le mot de passe.
 */
public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, RegisterRequest> {

    /** Extrait des mots de passe les plus utilisés, français et anglais. */
    private static final Set<String> COMMON = Set.of(
            "motdepasse", "password", "123456", "12345678", "123456789", "1234567890",
            "azerty", "azertyuiop", "qwerty", "qwertyuiop", "abc123", "password1",
            "motdepasse1", "soleil", "bonjour", "coucou", "doudou", "iloveyou",
            "admin123", "administrateur", "welcome", "letmein", "monkey", "dragon",
            "football", "princess", "sunshine", "chocolat", "nicolas", "jetaime");

    @Override
    public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
        // Les contraintes de présence et de longueur sont déjà portées par les
        // champs : on ne redit pas ici ce qu'elles signalent déjà.
        if (request == null || request.password() == null || request.email() == null) {
            return true;
        }

        String password = request.password().toLowerCase();
        boolean faible = COMMON.contains(password) || derivedFromEmail(password, request.email());

        if (faible) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    // Rattache l'erreur au champ password plutôt qu'à l'objet
                    // entier : le frontend sait alors quel champ surligner.
                    .addPropertyNode("password")
                    .addConstraintViolation();
        }

        return !faible;
    }

    /**
     * « jean@example.com » avec le mot de passe « jean2024 » : la partie avant
     * l'arobase est la première chose qu'un attaquant essaie.
     */
    private boolean derivedFromEmail(String password, String email) {
        String local = email.toLowerCase().split("@")[0];
        return local.length() >= 3 && password.contains(local);
    }
}
