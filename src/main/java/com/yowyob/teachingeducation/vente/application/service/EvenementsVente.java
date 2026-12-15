package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.LigneCommande;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Charges des événements publiés par le module vente (docs/evenements.md). Toute évolution se fait
 * en AJOUTANT des champs, jamais en en retirant.
 */
public final class EvenementsVente {

    public static final String PAIEMENT_CONFIRME = "vente.paiement.confirme";
    public static final String PAIEMENT_CONVERTI_EN_AVOIR = "vente.paiement.converti_en_avoir";

    private EvenementsVente() {
    }

    public static String clePaiementConfirme(UUID paiementId) {
        return "paiement-confirme:" + paiementId;
    }

    public static String clePaiementAvoir(UUID paiementId) {
        return "paiement-avoir:" + paiementId;
    }

    /**
     * {@code vente.paiement.confirme} — abonnés : M8 (droits d'accès, registre), M9 (notification et
     * facture).
     *
     * @param montantXaf       montant débité par Mobile Money (0 si la commande est couverte par l'avoir)
     * @param avoirUtiliseXaf  part réglée par l'avoir de l'apprenant
     * @param montantTotalXaf  montant de la commande = montantXaf + avoirUtiliseXaf
     * @param sousCommandes    une par vendeur ; leur somme vaut montantTotalXaf
     */
    public record PaiementConfirme(UUID paiementId, UUID commandeId, String acheteurId, long montantXaf,
            long avoirUtiliseXaf, long montantTotalXaf, String operateur, Instant confirmeLe,
            List<SousCommandeConfirmee> sousCommandes) {

        public static PaiementConfirme de(Commande commande, Paiement paiement) {
            List<SousCommandeConfirmee> sous = new ArrayList<>();
            commande.sousCommandes().forEach(s -> {
                List<UUID> unites = new ArrayList<>();
                List<LigneConfirmee> lignes = new ArrayList<>();
                for (LigneCommande l : s.lignes()) {
                    unites.addAll(l.uniteIds());
                    lignes.add(new LigneConfirmee(l.coursId(), List.copyOf(l.uniteIds()), l.coursComplet(),
                            l.montant()));
                }
                sous.add(new SousCommandeConfirmee(s.vendeurId(), s.montant(), unites, lignes));
            });
            return new PaiementConfirme(paiement.id(), commande.id(), commande.acheteurId(), paiement.montant(),
                    commande.avoirUtilise(), commande.montantTotal(), paiement.operateur().name(),
                    paiement.confirmeLe(), sous);
        }
    }

    /** @param unites toutes les unités achetées à ce vendeur (champ minimal du catalogue des événements) */
    public record SousCommandeConfirmee(String vendeurId, long montantXaf, List<UUID> unites,
            List<LigneConfirmee> lignes) {
    }

    /**
     * @param coursComplet passage au cours complet : les unités ajoutées plus tard au cours sont acquises
     *                     sans frais (modèle mathématique, règle 2.6), à la charge de M8
     */
    public record LigneConfirmee(UUID coursId, List<UUID> uniteIds, boolean coursComplet, long montantXaf) {
    }

    /**
     * {@code vente.paiement.converti_en_avoir} — abonné : M8 (écriture AVOIR du registre). Débit
     * confirmé que la plateforme ne peut pas honorer (règle 3.3) : aucun droit n'est créé.
     */
    public record PaiementConvertiEnAvoir(UUID paiementId, UUID commandeId, String acheteurId, long montantXaf,
            Instant convertiLe) {
    }
}
