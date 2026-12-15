package com.yowyob.teachingeducation.acces.domain;

/** Étape de l'abonnement d'un campus (RF-ABO-02). Calculée et fournie par le module institutions. */
public enum PhaseCampus {
    ACTIF,
    LECTURE_SEULE,
    EXPORT,
    BLOQUE,
    ANONYMISE;

    /** Les étudiants et formateurs lisent pendant l'abonnement et la lecture seule uniquement. */
    public boolean lectureOuverteAuxMembres() {
        return this == ACTIF || this == LECTURE_SEULE;
    }
}
