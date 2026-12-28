package com.yowyob.teachingeducation.plateforme.domain;

/**
 * Modèles utilisés par les modules (à compléter avec eux) :
 * <ul>
 *   <li>M2 comptes : {@link #EXPORT_PRET}</li>
 *   <li>M3 institutions : notifications de vérification et de cycle de vie</li>
 *   <li>M4 campus : {@link #RESSOURCE_DISPONIBLE}</li>
 *   <li>M5 évaluation : {@link #NOTE_PUBLIEE}</li>
 *   <li>M6 catalogue : {@link #COURS_SOUMIS}, {@link #COURS_DECIDE}, {@link #DOCUMENT_DELIVRE},
 *       {@link #RECONNAISSANCE_DECIDEE}</li>
 *   <li>M7 vente : {@link #PAIEMENT_CONFIRME}</li>
 *   <li>M9 plateforme : {@link #FICHIER_REFUSE}, {@link #SUPPORT_PLATEFORME},
 *       {@link #INVITATION_ECHEC} (alerte administrateur sur échec définitif d'une invitation)</li>
 * </ul>
 */
public enum ModeleNotification {
    INVITATION_MEMBRE,
    INVITATION_ECHEC,
    RESSOURCE_DISPONIBLE,
    PAIEMENT_CONFIRME,
    NOTE_PUBLIEE,
    INSTITUTION_A_VERIFIER,
    INSTITUTION_VERIFIEE,
    INSTITUTION_REFUSEE,
    INSTITUTION_SUSPENDUE,
    INSTITUTION_RETABLIE,
    INSTITUTION_REVOQUEE,
    DOCUMENT_DELIVRE,
    RECONNAISSANCE_DECIDEE,
    FICHIER_REFUSE,
    SUPPORT_PLATEFORME,
    ABONNEMENT_ECHEANCE,
    COURS_SOUMIS,
    COURS_DECIDE,
    EXPORT_PRET
}
