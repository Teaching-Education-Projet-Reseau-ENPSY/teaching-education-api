package com.yowyob.teachingeducation.vente.domain;

/**
 * Ce que le prestataire rapporte d'un paiement. Un débit n'est accepté que si l'état, le montant, la
 * devise et la référence correspondent à notre paiement (CU10 étape 6 ; exception 5d sinon).
 *
 * @param montant   montant débité, ou nul si le prestataire ne l'indique pas
 * @param reference référence de notre demande telle que le prestataire la renvoie (notre clé
 *                  d'idempotence), ou nulle
 */
public record ResultatPrestataire(EtatPrestataire etat, Long montant, String devise, String reference) {

    public ResultatPrestataire {
        if (etat == null) {
            throw new IllegalArgumentException("L'état rapporté par le prestataire est obligatoire.");
        }
    }

    public static ResultatPrestataire enCours() {
        return new ResultatPrestataire(EtatPrestataire.EN_COURS, null, null, null);
    }

    /** Montant, devise et référence identiques à ceux du paiement. */
    public boolean concorde(Paiement paiement) {
        return montant != null && montant == paiement.montant()
                && paiement.devise().equalsIgnoreCase(devise == null ? "" : devise)
                && paiement.cleIdempotence().equals(reference);
    }
}
