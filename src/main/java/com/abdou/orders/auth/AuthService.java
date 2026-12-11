package com.abdou.orders.auth;

import com.abdou.orders.auth.dto.RegisterRequest;
import com.abdou.orders.common.exception.EmailAlreadyUsedException;
import com.abdou.orders.user.Role;
import com.abdou.orders.user.User;
import com.abdou.orders.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Crée un compte avec le rôle USER. Le rôle ADMIN ne s'obtient jamais par
     * l'inscription : il est posé au démarrage par le DataInitializer, sinon
     * n'importe qui pourrait se déclarer administrateur.
     */
    @Transactional
    public User register(RegisterRequest request) {
        String email = normalize(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException(email);
        }

        // Le mot de passe en clair ne quitte jamais cette méthode : seul le
        // hash BCrypt est transmis à l'entité, et donc à la base.
        User user = new User(email, passwordEncoder.encode(request.password()), Role.USER);
        return userRepository.save(user);
    }

    /**
     * Les emails sont comparés en minuscules et sans espaces de bord, pour que
     * "Jean@Example.com " et "jean@example.com" soient bien le même compte.
     */
    private String normalize(String email) {
        return email.trim().toLowerCase();
    }
}
