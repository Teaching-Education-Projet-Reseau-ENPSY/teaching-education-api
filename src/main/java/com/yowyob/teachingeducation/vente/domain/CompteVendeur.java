package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;

/**
 * Où un vendeur encaisse : son organisation Yowyob (celle de l'institution, ou l'organisation
 * personnelle d'un formateur indépendant, matrice question 10) et le portefeuille de cette
 * organisation, qui reçoit la part {@code MERCHANT} de chaque séquestre.
 *
 * <p>Un vendeur sans portefeuille ne peut pas fixer d'offre : ses cours ne sont donc jamais en vente
 * (docs/kernel/sequestre.md, « Vendeur sans portefeuille »).
 *
 * @param portefeuilleId portefeuille constaté chez le Kernel à l'enregistrement ; il est relu à chaque
 *                       paiement
 */
public record CompteVendeur(String vendeurId, String organisationId, String portefeuilleId, Instant verifieLe) {

    public CompteVendeur {
        if (vendeurId == null || organisationId == null || organisationId.isBlank() || portefeuilleId == null
                || verifieLe == null) {
            throw new IllegalArgumentException("Compte vendeur incomplet.");
        }
    }
}
