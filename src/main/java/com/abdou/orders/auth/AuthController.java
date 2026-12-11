package com.abdou.orders.auth;

import com.abdou.orders.auth.dto.AuthResponse;
import com.abdou.orders.auth.dto.LoginRequest;
import com.abdou.orders.auth.dto.RegisterRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentification", description = "Inscription et connexion")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** {@code @Valid} déclenche la validation du DTO : un corps invalide part en 400. */
    @PostMapping("/register")
    @Operation(summary = "Créer un compte",
            description = "Crée un utilisateur avec le rôle USER et renvoie directement un jeton")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest body,
                                                 HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(body, clientKey(request)));
    }

    @PostMapping("/login")
    @Operation(summary = "Se connecter",
            description = "Renvoie un jeton JWT valide. Limité en nombre de tentatives par origine")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest body,
                                              HttpServletRequest request) {
        return ResponseEntity.ok(authService.login(body, clientKey(request)));
    }

    /**
     * Origine de l'appel, utilisée comme clé de limitation.
     *
     * <p>Derrière un hébergeur, {@code getRemoteAddr()} renvoie l'adresse du
     * proxy et non celle du client : tout le monde partagerait alors le même
     * quota. La propriété {@code server.forward-headers-strategy=framework}
     * fait résoudre l'en-tête {@code X-Forwarded-For} par Spring, si bien que
     * cette méthode renvoie la bonne adresse en local comme en production.
     */
    private String clientKey(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
