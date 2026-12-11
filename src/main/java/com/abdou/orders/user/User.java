package com.abdou.orders.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 180)
    private String email;

    /** Nom affiché dans l'interface et dans les commandes vues par l'ADMIN. */
    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    /** Toujours un hash BCrypt, jamais le mot de passe en clair. */
    @Column(nullable = false, length = 100)
    private String password;

    /**
     * STRING et pas ORDINAL : si un jour on ajoute un rôle dans l'enum,
     * un stockage par position corromprait les lignes existantes.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Constructeur sans argument exige par JPA. */
    protected User() {
    }

    public User(String email, String password, Role role, String fullName) {
        this.email = email;
        this.password = password;
        this.role = role;
        this.fullName = fullName;
    }

    /** La date de création est posée une seule fois, juste avant l'INSERT. */
    @jakarta.persistence.PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPassword() {
        return password;
    }

    public Role getRole() {
        return role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
