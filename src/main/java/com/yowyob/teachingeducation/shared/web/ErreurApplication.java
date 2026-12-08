package com.yowyob.teachingeducation.shared.web;

import org.springframework.http.HttpStatus;

/**
 * Erreur ATTENDUE de l'application : elle est renvoyée au client avec son statut, son code et son
 * message (format unique, voir {@link ErreurApi}).
 *
 * Les modules lèvent l'une des sous-classes ci-dessous plutôt qu'une exception générique ; le
 * message doit être compréhensible par l'utilisateur et ne révéler aucune donnée d'une autre
 * institution.
 */
public abstract class ErreurApplication extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    protected ErreurApplication(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus statut() {
        return statut;
    }

    /** Code stable, en majuscules, que le frontend peut tester (ex. DERNIER_ADMINISTRATEUR). */
    public String code() {
        return code;
    }
}
