package com.abdou.orders.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Format unique de toutes les réponses d'erreur de l'API.
 *
 * <pre>
 * {
 *   "timestamp": "2026-12-11T09:30:00Z",
 *   "status": 409,
 *   "error": "INSUFFICIENT_STOCK",
 *   "message": "Stock insuffisant pour 'Clavier' : demandé 5, disponible 2",
 *   "path": "/api/orders",
 *   "détails": []
 * }
 * </pre>
 *
 * {@code error} est un code stable, pense pour le frontend : il peut s'y fier
 * pour réagir, alors que {@code message} est destiné à l'humain et peut changer.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldError> details
) {

    /** Un champ invalide d'une requête, remonté par la validation Bean Validation. */
    public record FieldError(String field, String message) {
    }

    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(Instant.now(), status, error, message, path, List.of());
    }

    public static ApiError of(int status, String error, String message, String path, List<FieldError> details) {
        return new ApiError(Instant.now(), status, error, message, path, details);
    }
}
