package com.yowyob.teachingeducation.vente.domain;

import java.util.Set;

/**
 * États du paiement d'une commande par le séquestre du Kernel (docs/kernel/sequestre.md).
 *
 * <pre>
 *   PREPARE ──code saisi──▶ EN_COURS ──séquestre tenu──▶ TENU
 *   EN_COURS ──code refusé, solde insuffisant, aucun séquestre à la relecture──▶ ABANDONNE
 *   ABANDONNE ──nouvelle demande de code──▶ PREPARE
 *   TENU ──vérification réussie──▶ LIBERATION ──release accepté──▶ LIBERE
 *   TENU ──doublon ou cours indisponible──▶ REMBOURSEMENT ──refund accepté──▶ REMBOURSE
 * </pre>
 *
 * <p>LIBERATION et REMBOURSEMENT enregistrent la DÉCISION avant l'appel au Kernel : si la réponse se
 * perd, la tâche de rattrapage relit le séquestre et termine, sans jamais changer de décision.
 */
public enum EtatPaiement {
    PREPARE, EN_COURS, TENU, LIBERATION, LIBERE, REMBOURSEMENT, REMBOURSE, ABANDONNE;

    /** L'argent est (ou a été) bloqué dans un séquestre au nom de la commande. */
    public static final Set<EtatPaiement> SEQUESTRE_CREE = Set.of(TENU, LIBERATION, LIBERE, REMBOURSEMENT, REMBOURSE);

    /** États qui attendent encore une action de notre part, repris par la tâche de rattrapage. */
    public static final Set<EtatPaiement> A_RATTRAPER = Set.of(EN_COURS, TENU, LIBERATION, REMBOURSEMENT);

    /** Une nouvelle préparation (demande de code) est permise. */
    public boolean preparable() {
        return this == PREPARE || this == ABANDONNE;
    }

    public boolean estFinal() {
        return this == LIBERE || this == REMBOURSE;
    }
}
