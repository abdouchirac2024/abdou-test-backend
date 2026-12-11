package com.abdou.orders.auth.dto;

import com.abdou.orders.user.Role;
import com.abdou.orders.user.User;

/**
 * Vue publique d'un utilisateur. Le hash du mot de passe n'y figure pas :
 * on expose un DTO plutôt que l'entité pour ne jamais sérialiser ce champ
 * par accident.
 */
public record UserResponse(Long id, String fullName, String email, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }
}
