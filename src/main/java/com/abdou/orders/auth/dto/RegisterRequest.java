package com.abdou.orders.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Corps de POST /api/auth/register. Les contraintes sont vérifiées par
 * {@code @Valid} dans le contrôleur, avant d'atteindre le service.
 */
@StrongPassword
public record RegisterRequest(

        @Schema(example = "Abdou Chirac")
        @NotBlank(message = "Le nom est obligatoire")
        @Size(min = 2, max = 120, message = "Le nom doit faire entre 2 et 120 caractères")
        String fullName,

        @Schema(example = "client@example.com")
        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "L'email n'est pas valide")
        @Size(max = 180, message = "L'email ne doit pas dépasser 180 caractères")
        String email,

        @Schema(example = "motdepasse123")
        @NotBlank(message = "Le mot de passe est obligatoire")
        // 72 est la limite de BCrypt : au-delà, les caractères sont ignorés.
        @Size(min = 8, max = 72, message = "Le mot de passe doit faire entre 8 et 72 caractères")
        String password
) {
}
