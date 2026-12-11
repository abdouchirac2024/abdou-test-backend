package com.abdou.orders.auth.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Refuse les mots de passe manifestement faibles.
 *
 * <p>Posée sur la classe et non sur un champ, car la règle compare le mot de
 * passe à l'email : il faut voir les deux. L'erreur est malgré tout
 * rattachée au champ {@code password}, pour que le frontend l'affiche au
 * bon endroit.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPasswordValidator.class)
public @interface StrongPassword {

    String message() default "Ce mot de passe est trop courant ou trop proche de votre email";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
