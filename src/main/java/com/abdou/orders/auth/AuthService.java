package com.abdou.orders.auth;

import com.abdou.orders.auth.dto.AuthResponse;
import com.abdou.orders.auth.dto.LoginRequest;
import com.abdou.orders.auth.dto.RegisterRequest;
import com.abdou.orders.auth.dto.UserResponse;
import com.abdou.orders.common.exception.EmailAlreadyUsedException;
import com.abdou.orders.security.JwtService;
import com.abdou.orders.security.UserPrincipal;
import com.abdou.orders.user.Role;
import com.abdou.orders.user.User;
import com.abdou.orders.user.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuthAttemptLimiter attemptLimiter;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       AuthAttemptLimiter attemptLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.attemptLimiter = attemptLimiter;
    }

    /**
     * Crée un compte avec le rôle USER puis connecte directement l'utilisateur.
     * Le rôle ADMIN ne s'obtient jamais par l'inscription : il est posé au
     * démarrage par le DataInitializer, sinon n'importe qui pourrait se
     * déclarer administrateur.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request, String clientKey) {
        // Compté comme une tentative : sans cela, l'inscription deviendrait
        // le moyen de créer des comptes en masse.
        attemptLimiter.record(clientKey);

        String email = normalize(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException(email);
        }

        // Le mot de passe en clair ne quitte jamais cette méthode : seul le
        // hash BCrypt est transmis à l'entité, et donc à la base.
        User user = userRepository.save(new User(
                email, passwordEncoder.encode(request.password()), Role.USER, request.fullName().trim()));

        // Inscription aboutie : l'origine n'a rien de suspect, on repart à
        // zéro. Seules les tentatives échouées doivent s'accumuler.
        attemptLimiter.reset(clientKey);

        return buildResponse(UserPrincipal.from(user));
    }

    /**
     * Délègue la vérification du mot de passe à l'AuthenticationManager, qui
     * compare le hash BCrypt via le DaoAuthenticationProvider. En cas d'échec
     * il lève BadCredentialsException, traduite en 401 par le gestionnaire
     * global d'erreurs.
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request, String clientKey) {
        // Enregistré AVANT la vérification : une tentative compte même quand
        // elle échoue, c'est tout l'intérêt face à une attaque par force brute.
        attemptLimiter.record(clientKey);

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalize(request.email()), request.password()));

        // Connexion réussie : l'origine n'est pas suspecte, on repart à zéro.
        attemptLimiter.reset(clientKey);

        return buildResponse((UserPrincipal) authentication.getPrincipal());
    }

    private AuthResponse buildResponse(UserPrincipal principal) {
        String token = jwtService.generateToken(principal);
        UserResponse user = new UserResponse(
                principal.getId(), principal.getFullName(), principal.getUsername(), principal.getRole());
        return AuthResponse.of(token, jwtService.getExpirationMs(), user);
    }

    /**
     * Les emails sont comparés en minuscules et sans espaces de bord, pour que
     * "Jean@Example.com " et "jean@example.com" soient bien le même compte.
     */
    private String normalize(String email) {
        return email.trim().toLowerCase();
    }
}
