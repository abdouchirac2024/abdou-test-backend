package com.abdou.orders.security;

import com.abdou.orders.common.exception.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Appelé quand l'utilisateur est bien authentifié mais que son rôle ne suffit
 * pas, par exemple un USER sur une route réservée à l'ADMIN. Même raison que
 * {@link RestAuthenticationEntryPoint} : on réécrit le format {@link ApiError}
 * parce qu'on est hors de portée du gestionnaire global.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiError body = ApiError.of(
                HttpStatus.FORBIDDEN.value(),
                "FORBIDDEN",
                "Vous n'avez pas les droits nécessaires pour cette action",
                request.getRequestURI());

        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
