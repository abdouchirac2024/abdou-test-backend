package com.abdou.orders.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI, servie sur /swagger-ui.html.
 *
 * <p>Le schéma de sécurité déclaré ici fait apparaître le bouton
 * « Authorize » dans Swagger UI : on y colle le jeton renvoyé par
 * /api/auth/login et toutes les requêtes suivantes partent avec l'en-tête
 * {@code Authorization: Bearer ...}, ce qui permet d'essayer les routes
 * protégées sans outil externe.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ordersOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("API de gestion de commandes")
                        .version("1.0")
                        .description("""
                                Catalogue de produits, panier et commandes avec gestion du stock.

                                **Comment essayer les routes protégées :**
                                1. `POST /api/auth/register` ou `POST /api/auth/login`
                                2. Copier la valeur du champ `token`
                                3. Cliquer sur **Authorize** en haut à droite et coller le jeton
                                """)
                        .contact(new Contact().name("Abdou Chirac")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                // Affiche "JWT" dans l'interface ; Swagger ajoute
                                // lui-même le préfixe "Bearer " à l'en-tête.
                                .bearerFormat("JWT")
                                .description("Jeton renvoyé par /api/auth/login")));
    }
}
