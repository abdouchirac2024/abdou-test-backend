package com.abdou.orders.auth.dto;

/**
 * Réponse de l'inscription et de la connexion.
 *
 * @param token     le JWT à renvoyer dans l'en-tête Authorization
 * @param tokenType toujours "Bearer", pour que le client sache quoi préfixer
 * @param expiresIn durée de validité en millisecondes
 * @param user      le compte connecté, pour éviter un appel supplémentaire
 */
public record AuthResponse(String token, String tokenType, long expiresIn, UserResponse user) {

    public static AuthResponse of(String token, long expiresIn, UserResponse user) {
        return new AuthResponse(token, "Bearer", expiresIn, user);
    }
}
