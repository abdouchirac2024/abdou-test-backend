package com.abdou.orders.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Lit le jeton de l'en-tête {@code Authorization: Bearer ...} et, s'il est
 * valide, place l'utilisateur dans le {@code SecurityContext} de la requête.
 *
 * <p>Il hérite de {@link OncePerRequestFilter} pour ne s'exécuter qu'une fois
 * par requête, même quand Spring effectue une redirection interne (erreur,
 * forward) qui repasserait sinon dans la chaîne.
 *
 * <p>Ce filtre n'interdit rien lui-même : il se contente d'authentifier.
 * Si le jeton manque ou est invalide, il laisse passer sans authentification
 * et ce sont les règles de {@code SecurityConfig} qui décideront, via
 * {@link RestAuthenticationEntryPoint}, de renvoyer un 401.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String HEADER = "Authorization";
    private static final String PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    public JwtAuthFilter(JwtService jwtService, UserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String token = extractToken(request);

        // Pas de token, ou utilisateur déjà authentifié : rien à faire ici.
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                // extractEmail vérifie d'abord la signature et l'expiration.
                String email = jwtService.extractEmail(token);
                UserDetails userDetails = userDetailsService.loadUserByUsername(email);

                // Le mot de passe est volontairement null : il a déjà été vérifié
                // à la connexion, et ce constructeur à trois arguments produit
                // une authentification marquée comme déjà validée.
                var authentication = new UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                SecurityContextHolder.getContext().setAuthentication(authentication);

            } catch (JwtException | IllegalArgumentException ex) {
                // Jeton expiré, signature fausse ou format invalide : on laisse
                // le contexte vide, la requête sera refusée plus loin si la
                // route est protégée. On ne coupe pas la chaîne ici, sinon les
                // routes publiques deviendraient inaccessibles avec un vieux token.
                log.debug("Jeton JWT rejeté : {}", ex.getMessage());
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader(HEADER);
        if (header == null || !header.startsWith(PREFIX)) {
            return null;
        }
        String token = header.substring(PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}
