package com.yowyob.teachingeducation.vente.domain;

import java.util.Set;

/**
 * États d'un paiement (cahier de conception, figure 2.12). Un paiement confirmé est définitif.
 *
 * <pre>
 *   INITIE ──notification vérifiée──▶ CONFIRME
 *   INITIE ──refus ou annulation──▶ ECHOUE
 *   INITIE ──aucune nouvelle──▶ INCONNU ──rapprochement toutes les 15 min──▶ CONFIRME | ECHOUE
 * </pre>
 */
public enum EtatPaiement {
    INITIE, INCONNU, CONFIRME, ECHOUE;

    /** États dont on attend encore l'issue auprès du prestataire. */
    public static final Set<EtatPaiement> EN_COURS = Set.of(INITIE, INCONNU);

    public boolean estEnCours() {
        return EN_COURS.contains(this);
    }
}
