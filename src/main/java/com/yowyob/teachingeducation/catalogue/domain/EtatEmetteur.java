package com.yowyob.teachingeducation.catalogue.domain;

/**
 * État d'une institution émettrice, tel que M6 le connaît par les événements de M3
 * ({@code institutions.institution.*}). {@code INCONNUE} : aucun événement reçu, donc pas habilitée.
 */
public enum EtatEmetteur {
    VERIFIEE, SUSPENDUE, REVOQUEE, INCONNUE;

    /** Seule une institution vérifiée définit des règles et délivre des documents (TE-14-03). */
    public boolean habilite() {
        return this == VERIFIEE;
    }
}
