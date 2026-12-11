package com.abdou.orders.security;

import com.abdou.orders.user.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pont entre la table users et Spring Security. Utilisé à la connexion
 * (vérification du mot de passe) et par le filtre JWT à chaque requête.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(email.trim().toLowerCase())
                .map(UserPrincipal::from)
                // Spring convertit cette exception en BadCredentialsException :
                // le client ne peut donc pas distinguer "email inconnu" de
                // "mot de passe faux" et deviner qui est inscrit.
                .orElseThrow(() -> new UsernameNotFoundException("Utilisateur introuvable : " + email));
    }
}
