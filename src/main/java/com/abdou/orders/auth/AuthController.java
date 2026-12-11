package com.abdou.orders.auth;

import com.abdou.orders.auth.dto.RegisterRequest;
import com.abdou.orders.auth.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
    @Operation(summary = "Créer un compte", description = "Crée un utilisateur avec le rôle USER")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse body = UserResponse.from(authService.register(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
