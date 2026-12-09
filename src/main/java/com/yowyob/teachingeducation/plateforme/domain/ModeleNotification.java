package com.yowyob.teachingeducation.plateforme.domain;

/** Modèles métier envoyés via le core NOTIFICATION. Les autres modules n'inventent pas de canal. */
public enum ModeleNotification {
    INVITATION_MEMBRE,
    RESSOURCE_DISPONIBLE,
    PAIEMENT_CONFIRME,
    NOTE_PUBLIEE,
    INSTITUTION_VERIFIEE,
    FICHIER_REFUSE,
    SUPPORT_PLATEFORME,
    ABONNEMENT_ECHEANCE
}
