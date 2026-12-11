package com.abdou.orders.common.exception;

/** Inscription avec un email déjà pris. Rendue en 409. */
public class EmailAlreadyUsedException extends RuntimeException {

    public EmailAlreadyUsedException(String email) {
        super("Un compte existe déjà avec l'email '%s'".formatted(email));
    }
}
