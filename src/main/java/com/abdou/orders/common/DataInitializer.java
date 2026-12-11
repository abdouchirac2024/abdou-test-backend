package com.abdou.orders.common;

import com.abdou.orders.user.Role;
import com.abdou.orders.user.User;
import com.abdou.orders.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée le compte ADMIN au démarrage, à partir des variables d'environnement.
 *
 * <p>C'est le seul moyen d'obtenir le rôle ADMIN : l'inscription publique
 * force toujours USER. Sans cela, il faudrait soit écrire un administrateur
 * en dur dans une migration, soit exposer une route d'élévation de rôle,
 * deux options qu'on ne veut pas dans une API publique.
 *
 * <p>Si {@code ADMIN_PASSWORD} n'est pas renseigné, aucun compte n'est créé :
 * un mot de passe par défaut connu de tous serait pire que pas d'ADMIN.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public DataInitializer(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.admin.email}") String adminEmail,
                           @Value("${app.admin.password}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminPassword == null || adminPassword.isBlank()) {
            log.warn("ADMIN_PASSWORD non renseigné : aucun compte administrateur n'est créé");
            return;
        }

        String email = adminEmail.trim().toLowerCase();

        // Idempotent : au redémarrage suivant, le compte existe déjà et son
        // mot de passe n'est pas écrasé.
        if (userRepository.existsByEmail(email)) {
            log.info("Compte administrateur déjà présent : {}", email);
            return;
        }

        userRepository.save(
                new User(email, passwordEncoder.encode(adminPassword), Role.ADMIN, "Administrateur"));
        log.info("Compte administrateur créé : {}", email);
    }
}
