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
 *
 * <p>{@code vente.paiement.converti_en_avoir} n'est plus publié depuis l'abandon de l'avoir
 * (27/12/2026).
 */
public final class EvenementsVente {

    public static final String PAIEMENT_CONFIRME = "vente.paiement.confirme";
    public static final String SEQUESTRE_LIBERE = "vente.sequestre.libere";
    public static final String PAIEMENT_REMBOURSE = "vente.paiement.rembourse";

    /** Moyen de règlement annoncé dans {@code vente.paiement.confirme} ({@code operateur}). */
    public static final String PORTEFEUILLE = "PORTEFEUILLE";

    private EvenementsVente() {
    }

    public static String clePaiementConfirme(UUID paiementId) {
        return "paiement-confirme:" + paiementId;
    }

    public static String cleSequestreLibere(String sequestreId) {
        return "sequestre-libere:" + sequestreId;
    }

    public static String clePaiementRembourse(UUID paiementId) {
        return "paiement-rembourse:" + paiementId;
    }

    /**
     * {@code vente.paiement.confirme} — publié UNE fois, quand le séquestre est tenu. Abonnés : M8
     * (droit ACHAT), M9 (notification).
     *
     * @param montantXaf      montant mis en séquestre
     * @param avoirUtiliseXaf toujours 0 (plus d'avoir)
     * @param montantTotalXaf montant de la commande = montantXaf
     * @param operateur       {@value #PORTEFEUILLE} : réglé depuis le portefeuille Yowyob de l'acheteur
     * @param sousCommandes   une seule : un séquestre par vendeur
     * @param sequestreId     ajouté avec le séquestre
     */
    public record PaiementConfirme(UUID paiementId, UUID commandeId, String acheteurId, long montantXaf,
            long avoirUtiliseXaf, long montantTotalXaf, String operateur, Instant confirmeLe,
            List<SousCommandeConfirmee> sousCommandes, String sequestreId) {

        public static PaiementConfirme de(Commande commande, Paiement paiement) {
            return new PaiementConfirme(paiement.id(), commande.id(), commande.acheteurId(), paiement.montant(), 0,
                    commande.montantTotal(), PORTEFEUILLE, paiement.tenuLe(), versSousCommandes(commande),
                    paiement.sequestreId());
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
     * {@code vente.sequestre.libere} — publié après un {@code POST /escrows/{id}/release} réussi.
     * Abonné : M8 (registre : vente, part vendeur, commission). montantXaf = partVendeurXaf +
     * partPlateformeXaf.
     *
     * @param vendeurId organisation Yowyob du vendeur (propriétaire du portefeuille MERCHANT)
     */
    public record SequestreLibere(String sequestreId, UUID paiementId, UUID commandeId, String vendeurId,
            String acheteurId, long montantXaf, long partVendeurXaf, long partPlateformeXaf, Instant libereLe) {

        public static SequestreLibere de(Paiement p) {
            return new SequestreLibere(p.sequestreId(), p.id(), p.commandeId(), p.organisationVendeur(),
                    p.acheteurId(), p.montant(), p.parts().partVendeur(), p.parts().partPlateforme(), p.libereLe());
        }
    }

    /**
     * {@code vente.paiement.rembourse} — doublon ou cours indisponible, après un
     * {@code POST /escrows/{id}/refund} réussi. Abonné : M8 (droit ACHAT révoqué, vente annulée au
     * registre). Un seul séquestre par paiement : {@code lignes} est omis, tous les droits du paiement
     * sont révoqués.
     *
     * @param avoirRestitueXaf toujours 0 (plus d'avoir)
     * @param motif            {@code DOUBLON} ou {@code COURS_INDISPONIBLE}
     */
    public record PaiementRembourse(UUID paiementId, UUID commandeId, String acheteurId, String sequestreId,
            long montantXaf, long avoirRestitueXaf, String motif, Instant rembourseLe) {

        public static PaiementRembourse de(Paiement p) {
            return new PaiementRembourse(p.id(), p.commandeId(), p.acheteurId(), p.sequestreId(), p.montant(), 0,
                    p.motif(), p.rembourseLe());
        }
    }

    private static List<SousCommandeConfirmee> versSousCommandes(Commande commande) {
        List<SousCommandeConfirmee> sous = new ArrayList<>();
        commande.sousCommandes().forEach(s -> {
            List<UUID> unites = new ArrayList<>();
            List<LigneConfirmee> lignes = new ArrayList<>();
            for (LigneCommande l : s.lignes()) {
                unites.addAll(l.uniteIds());
                lignes.add(new LigneConfirmee(l.coursId(), List.copyOf(l.uniteIds()), l.coursComplet(), l.montant()));
            }
            sous.add(new SousCommandeConfirmee(s.vendeurId(), s.montant(), unites, lignes));
        });
        return sous;
    }
}
