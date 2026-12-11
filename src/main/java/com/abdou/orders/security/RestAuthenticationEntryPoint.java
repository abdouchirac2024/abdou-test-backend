package com.abdou.orders.security;

import com.abdou.orders.common.exception.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Appelé quand une route protégée est demandée sans authentification valide
 * (pas de token, token expiré ou signature invalide).
 *
 * <p>Ce cas se produit dans la chaîne de filtres, avant tout contrôleur :
 * le {@code GlobalExceptionHandler} ne le voit donc jamais. On écrit ici le
 * même {@link ApiError} à la main pour garder un format d'erreur unique.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiError body = ApiError.of(
                HttpStatus.UNAUTHORIZED.value(),
                "UNAUTHENTICATED",
                "Authentification requise : token absent, invalide ou expiré",
                request.getRequestURI());

        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
