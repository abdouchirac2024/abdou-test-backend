package com.abdou.orders.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * Traduit chaque exception en une réponse {@link ApiError}, pour que l'API
 * n'ait qu'un seul format d'erreur, quel que soit l'endroit où ça casse.
 *
 * <p>Attention : les erreurs levées <em>avant</em> d'arriver au contrôleur
 * (absence de token, token expiré) sont traitées par la chaîne de filtres de
 * Spring Security, hors de portée d'un {@code @RestControllerAdvice} ; c'est
 * {@code SecurityConfig} qui leur applique le même format.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 400 : un ou plusieurs champs du corps de la requête sont invalides. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex,
                                                     HttpServletRequest request) {
        List<ApiError.FieldError> details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiError.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();

        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Les données envoyées sont invalides", request, details);
    }

    /** 400 : JSON illisible, par exemple une accolade manquante ou un type impossible. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                         HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
                "Le corps de la requête est illisible ou mal formé", request, List.of());
    }

    /** 400 : un paramètre d'URL n'a pas le bon type, par exemple /api/products/abc. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                       HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER",
                "Le paramètre '%s' est invalide".formatted(ex.getName()), request, List.of());
    }

    /** 401 : email ou mot de passe faux à la connexion. */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiError> handleBadCredentials(BadCredentialsException ex,
                                                         HttpServletRequest request) {
        // Message volontairement vague : on ne dit pas lequel des deux est faux,
        // sinon l'API permet de deviner quels emails sont inscrits.
        return build(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                "Email ou mot de passe incorrect", request, List.of());
    }

    /** 403 : authentifié, mais le rôle ne suffit pas (USER sur une route ADMIN). */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex,
                                                       HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "Vous n'avez pas les droits nécessaires pour cette action", request, List.of());
    }

    /** 404 : ressource absente, ou qui ne vous appartient pas. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException ex,
                                                   HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", ex.getMessage(), request, List.of());
    }

    /** 404 : aucune route ne correspond à l'URL appelée. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoRoute(NoResourceFoundException ex,
                                                  HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                "Aucune ressource à cette adresse", request, List.of());
    }

    /** 409 : stock insuffisant, la commande entière est refusée. */
    @ExceptionHandler(InsufficientStockException.class)
    public ResponseEntity<ApiError> handleInsufficientStock(InsufficientStockException ex,
                                                            HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", ex.getMessage(), request, List.of());
    }

    /** 409 : email déjà inscrit. */
    @ExceptionHandler(EmailAlreadyUsedException.class)
    public ResponseEntity<ApiError> handleEmailAlreadyUsed(EmailAlreadyUsedException ex,
                                                           HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "EMAIL_ALREADY_USED", ex.getMessage(), request, List.of());
    }

    /** 409 : produit encore référencé par une commande. */
    @ExceptionHandler(ProductInUseException.class)
    public ResponseEntity<ApiError> handleProductInUse(ProductInUseException ex,
                                                       HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "PRODUCT_IN_USE", ex.getMessage(), request, List.of());
    }

    /** 409 : transition de statut impossible sur une commande. */
    @ExceptionHandler(InvalidOrderStateException.class)
    public ResponseEntity<ApiError> handleInvalidOrderState(InvalidOrderStateException ex,
                                                            HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INVALID_ORDER_STATE", ex.getMessage(), request, List.of());
    }

    /**
     * 429 : trop de tentatives depuis la même origine.
     *
     * <p>L'en-tête {@code Retry-After} est renseigné pour qu'un client
     * correct sache quand réessayer au lieu de marteler l'API.
     */
    @ExceptionHandler(TooManyAttemptsException.class)
    public ResponseEntity<ApiError> handleTooManyAttempts(TooManyAttemptsException ex,
                                                          HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(ApiError.of(HttpStatus.TOO_MANY_REQUESTS.value(), "TOO_MANY_ATTEMPTS",
                        ex.getMessage(), request.getRequestURI()));
    }

    /**
     * 500 : filet de sécurité. On journalise la pile côté serveur mais on ne
     * renvoie jamais le détail technique au client, qui pourrait y lire des
     * informations sur la structure interne de l'application.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Erreur inattendue sur {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Une erreur interne est survenue", request, List.of());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String code, String message,
                                           HttpServletRequest request,
                                           List<ApiError.FieldError> details) {
        return ResponseEntity.status(status)
                .body(ApiError.of(status.value(), code, message, request.getRequestURI(), details));
    }
}
