package com.abdou.orders.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Fabrique et vérifie les jetons JWT.
 *
 * <p>Le jeton est signé en HMAC-SHA256 avec un secret connu du seul serveur :
 * il est lisible par tous mais ne peut pas être forgé. On n'y met donc aucune
 * donnée sensible, seulement l'email et le rôle.
 */
@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-ms}") long expirationMs) {

        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        // HMAC-SHA256 exige une clé d'au moins 256 bits. On échoue au démarrage
        // plutôt que de laisser tourner une API signée avec un secret faible.
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET doit faire au moins 32 caractères (256 bits). Générer avec : openssl rand -base64 48");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = expirationMs;
    }

    /** Le sujet du jeton est l'email ; le rôle et le nom y sont ajoutés pour le frontend. */
    public String generateToken(UserPrincipal principal) {
        Date now = new Date();

        return Jwts.builder()
                .subject(principal.getUsername())
                .claim("role", principal.getRole().name())
                .claim("name", principal.getFullName())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Vérifie la signature et la date d'expiration, puis renvoie l'email.
     * Lève une {@code JwtException} si le jeton est invalide : c'est
     * l'unique point de confiance, le contenu n'est jamais lu sans contrôle.
     */
    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
