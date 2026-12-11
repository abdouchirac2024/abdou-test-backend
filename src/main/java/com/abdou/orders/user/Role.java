package com.abdou.orders.user;

/**
 * Les deux rôles de l'application. Le nom est stocké en clair en base
 * (colonne users.role) et devient l'autorité "ROLE_USER" / "ROLE_ADMIN"
 * côté Spring Security.
 */
public enum Role {
    USER,
    ADMIN
}
