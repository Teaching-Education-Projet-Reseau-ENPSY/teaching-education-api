package com.yowyob.teachingeducation.vente.domain;

/**
 * États d'une commande (cahier de conception, figure 2.11), avec le séquestre du Kernel
 * (docs/kernel/sequestre.md).
 *
 * <pre>
 *   EN_ATTENTE ──code saisi (mise à jour conditionnelle, une seule tentative)──▶ PAIEMENT_EN_COURS
 *   PAIEMENT_EN_COURS ──séquestre tenu──▶ PAYEE
 *   PAIEMENT_EN_COURS ──code refusé, solde insuffisant, aucun séquestre──▶ EN_ATTENTE
 *   EN_ATTENTE ──24 h sans paiement──▶ EXPIREE
 *   PAYEE ──doublon ou cours indisponible, avant libération──▶ REMBOURSEE
 * </pre>
 *
 * <p>ECHOUEE et COMPENSEE viennent de l'ancien paiement Mobile Money (avec avoir) : plus aucune
 * transition n'y mène, elles ne servent qu'à relire les commandes déjà enregistrées.
 */
public enum EtatCommande {
    EN_ATTENTE, PAIEMENT_EN_COURS, PAYEE, EXPIREE, REMBOURSEE,
    /** Ancien mode de paiement, plus atteint. */
    ECHOUEE,
    /** Ancien mode de paiement (avoir), plus atteint. */
    COMPENSEE;

    public boolean estFinal() {
        return this == PAYEE || this == EXPIREE || this == REMBOURSEE || this == ECHOUEE || this == COMPENSEE;
    }
}
