package com.abdou.orders.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Corps de POST /api/auth/login. */
public record LoginRequest(

        @Schema(example = "client@example.com")
        @NotBlank(message = "L'email est obligatoire")
        String email,

        @Schema(example = "motdepasse123")
        @NotBlank(message = "Le mot de passe est obligatoire")
        String password
) {
}
