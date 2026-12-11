package com.abdou.orders.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Utilisé à la connexion et par le filtre JWT : l'email est l'identifiant. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
