package com.yowyob.teachingeducation.vente.domain;

/** État d'un paiement tel que le prestataire le rapporte. */
public enum EtatPrestataire {
    /** Débit effectué. */
    CONFIRME,
    /** Refusé, annulé ou expiré chez le prestataire. */
    ECHOUE,
    /** Pas encore d'issue (l'apprenant n'a pas validé sur son téléphone, réseau…). */
    EN_COURS
}
