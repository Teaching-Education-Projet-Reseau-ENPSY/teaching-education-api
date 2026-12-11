package com.yowyob.teachingeducation.vente.domain;

/** Changement d'état interdit par le diagramme d'états (commande ou paiement). */
public class TransitionInterditeException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public TransitionInterditeException(String message) {
        super(message);
    }
}
