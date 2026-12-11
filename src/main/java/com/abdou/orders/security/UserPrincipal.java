package com.abdou.orders.security;

import com.abdou.orders.user.Role;
import com.abdou.orders.user.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * L'utilisateur connecté, tel que Spring Security le manipule.
 *
 * <p>On porte l'{@code id} en plus de l'email : les contrôleurs récupèrent
 * ainsi directement l'identifiant du propriétaire d'une commande via
 * {@code @AuthenticationPrincipal}, sans relire la base à chaque requête.
 */
public class UserPrincipal implements UserDetails {

    private final Long id;
    private final String email;
    private final String password;
    private final Role role;
    private final String fullName;

    public UserPrincipal(Long id, String email, String password, Role role, String fullName) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.role = role;
        this.fullName = fullName;
    }

    public static UserPrincipal from(User user) {
        return new UserPrincipal(
                user.getId(), user.getEmail(), user.getPassword(), user.getRole(), user.getFullName());
    }

    public String getFullName() {
        return fullName;
    }

    public Long getId() {
        return id;
    }

    public Role getRole() {
        return role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /**
     * Spring Security attend le préfixe "ROLE_" pour que {@code hasRole('ADMIN')}
     * fonctionne ; l'enum, lui, ne stocke que "ADMIN".
     */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    /** L'identifiant de connexion est l'email, pas un nom d'utilisateur. */
    @Override
    public String getUsername() {
        return email;
    }
}
