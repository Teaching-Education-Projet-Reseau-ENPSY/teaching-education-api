package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Écriture de l'avoir d'un apprenant, en ajout seul. Un seul mouvement par commande et par motif :
 * rejouer une confirmation ne crée pas un second avoir (T11).
 *
 * @param montant    montant positif ; le sens vient du motif
 * @param paiementId paiement à l'origine d'un crédit {@link MotifAvoir#DEBIT_NON_HONORE}, nul sinon
 */
public record MouvementAvoir(UUID id, String acheteurId, long montant, UUID commandeId, UUID paiementId,
        MotifAvoir motif, Instant creeLe) {

    public MouvementAvoir {
        if (id == null || acheteurId == null || commandeId == null || motif == null || creeLe == null) {
            throw new IllegalArgumentException("Mouvement d'avoir incomplet.");
        }
        if ((motif == MotifAvoir.DEBIT_NON_HONORE) != (paiementId != null)) {
            throw new IllegalArgumentException("Seul un débit non honoré est rattaché à un paiement.");
        }
        if (montant <= 0) {
            throw new IllegalArgumentException("Le montant d'un mouvement d'avoir est strictement positif.");
        }
    }

    /** Mouvement lié à une commande (utilisation, restitution, reprise). */
    public static MouvementAvoir commande(String acheteurId, long montant, UUID commandeId, MotifAvoir motif,
            Instant le) {
        return new MouvementAvoir(UUID.randomUUID(), acheteurId, montant, commandeId, null, motif, le);
    }

    /** Crédit d'un débit confirmé que la plateforme ne peut pas honorer (règle 3.3). */
    public static MouvementAvoir debitNonHonore(String acheteurId, long montant, UUID commandeId, UUID paiementId,
            Instant le) {
        return new MouvementAvoir(UUID.randomUUID(), acheteurId, montant, commandeId, paiementId,
                MotifAvoir.DEBIT_NON_HONORE, le);
    }

    /** Montant signé : positif pour un crédit, négatif pour un débit. */
    public long montantSigne() {
        return motif.signe() * montant;
    }
}
