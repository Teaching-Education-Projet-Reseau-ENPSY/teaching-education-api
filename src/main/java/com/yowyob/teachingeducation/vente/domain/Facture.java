package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Facture d'une commande payée (CU28 étape 5). Une seule par commande ; numérotation continue
 * {@code FV-<année>-<numéro sur 6 chiffres>}. Conservée sans données personnelles après la
 * suppression du compte de l'acheteur.
 *
 * @param moyen moyen de règlement : {@value #PORTEFEUILLE} depuis le séquestre ; MTN, ORANGE ou AVOIR
 *              pour les factures de l'ancien paiement Mobile Money
 */
public record Facture(UUID id, String numero, UUID commandeId, String acheteurId, List<LigneCommande> lignes,
        long montantTotal, long avoirUtilise, long montantPaye, String moyen, Instant emiseLe) {

    public Facture {
        if (id == null || numero == null || commandeId == null || acheteurId == null || emiseLe == null) {
            throw new IllegalArgumentException("Facture incomplète.");
        }
        lignes = List.copyOf(lignes);
        if (montantTotal != avoirUtilise + montantPaye) {
            throw new IllegalArgumentException("Le total d'une facture est la somme de l'avoir utilisé et du montant payé.");
        }
    }

    /** Règlement depuis le portefeuille Yowyob de l'acheteur (séquestre). */
    public static final String PORTEFEUILLE = "PORTEFEUILLE";

    public static String numero(int annee, long sequence) {
        return String.format("FV-%d-%06d", annee, sequence);
    }

    public static Facture pour(Commande commande, String numero, Instant le) {
        return new Facture(UUID.randomUUID(), numero, commande.id(), commande.acheteurId(), commande.lignes(),
                commande.montantTotal(), commande.avoirUtilise(), commande.montantAPayer(), PORTEFEUILLE, le);
    }
}
