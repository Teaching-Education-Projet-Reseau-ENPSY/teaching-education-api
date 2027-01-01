package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Paiement d'une commande par le séquestre du Kernel (docs/kernel/sequestre.md ; CU10). Un seul par
 * commande : une tentative abandonnée (code refusé, solde insuffisant) est préparée de nouveau sous le
 * même identifiant, qui sert de clé aux événements ({@code paiement-confirme:<id>}).
 *
 * @param vendeurId          vendeur du cours (identifiant utilisateur de la place de marché)
 * @param organisationVendeur organisation Yowyob du vendeur, propriétaire du portefeuille MERCHANT ;
 *                           nulle pour une commande gratuite
 * @param parts              montant et parts, FIGÉS à la préparation
 * @param portefeuilles      portefeuilles payeur, vendeur et plateforme, figés avec les parts ; nuls pour
 *                           une commande gratuite
 * @param sequestreId        identifiant du séquestre chez le Kernel, connu une fois tenu
 * @param motif              raison d'un abandon ou d'un remboursement
 * @param enCoursDepuis      instant où le code a été soumis (âge pour la tâche de rattrapage)
 */
public record Paiement(UUID id, UUID commandeId, String acheteurId, String vendeurId, String organisationVendeur,
        PartsSequestre parts, Portefeuilles portefeuilles, EtatPaiement etat, String sequestreId, String motif,
        Instant creeLe, Instant enCoursDepuis, Instant tenuLe, Instant libereLe, Instant rembourseLe) {

    public static final String DEVISE = "XAF";
    /** {@code subjectType} de nos séquestres. */
    public static final String SUJET = "TE_COMMANDE";

    public static final String DOUBLON = "DOUBLON";
    /** Séquestre à rendre hors du parcours normal : parts discordantes, séquestre égaré, administrateur. */
    public static final String PANNE = "PANNE";
    public static final String COURS_INDISPONIBLE = "COURS_INDISPONIBLE";
    public static final String CODE_REFUSE = "CODE_REFUSE";
    public static final String SOLDE_INSUFFISANT = "SOLDE_INSUFFISANT";
    public static final String AUCUN_SEQUESTRE = "AUCUN_SEQUESTRE";
    /** Refus du Kernel (4xx) dont le code d'erreur n'est pas reconnu : rien n'a été prélevé. */
    public static final String REFUSE = "REFUSE";

    public Paiement {
        if (id == null || commandeId == null || acheteurId == null || vendeurId == null || parts == null
                || etat == null || creeLe == null) {
            throw new IllegalArgumentException("Paiement incomplet.");
        }
        if (parts.montant() > 0 && (organisationVendeur == null || portefeuilles == null)) {
            throw new IllegalArgumentException("Un séquestre désigne l'organisation et les portefeuilles.");
        }
    }

    /** Portefeuilles Yowyob du séquestre. */
    public record Portefeuilles(String acheteur, String vendeur, String plateforme) {
        public Portefeuilles {
            if (acheteur == null || vendeur == null || plateforme == null) {
                throw new IllegalArgumentException("Les trois portefeuilles du séquestre sont obligatoires.");
            }
        }
    }

    /**
     * Préparation (avant la demande du code) d'une commande payable.
     *
     * @param id identifiant d'une tentative précédente abandonnée, ou nul pour un premier paiement
     */
    public static Paiement preparer(UUID id, Commande commande, String organisationVendeur, PartsSequestre parts,
            Portefeuilles portefeuilles, Instant le) {
        if (!commande.estPayable(le)) {
            throw new TransitionInterditeException("Seule une commande en attente, dans son délai, peut être payée.");
        }
        if (parts.montant() != commande.montantAPayer()) {
            throw new IllegalArgumentException("Le séquestre porte exactement le montant de la commande.");
        }
        return new Paiement(id == null ? UUID.randomUUID() : id, commande.id(), commande.acheteurId(),
                commande.vendeurId(), organisationVendeur, parts, portefeuilles, EtatPaiement.PREPARE, null, null, le,
                null, null, null, null);
    }

    /**
     * Commande de montant nul (passage au cours complet déjà entièrement payé) : réglée sans séquestre
     * ni appel au Kernel, directement à l'état final LIBERE.
     */
    public static Paiement sansSequestre(Commande commande, Instant le) {
        if (commande.montantAPayer() != 0) {
            throw new IllegalArgumentException("Seule une commande gratuite se règle sans séquestre.");
        }
        return new Paiement(UUID.randomUUID(), commande.id(), commande.acheteurId(), commande.vendeurId(), null,
                PartsSequestre.aucune(), null, EtatPaiement.LIBERE, null, null, le, null, le, le, null);
    }

    public long montant() {
        return parts.montant();
    }

    public String devise() {
        return DEVISE;
    }

    public boolean estDe(String utilisateurId) {
        return acheteurId.equals(utilisateurId);
    }

    /**
     * Une nouvelle préparation (demande de code) est permise : préparation en cours, tentative
     * abandonnée, ou séquestre rendu avant d'avoir été tenu (parts discordantes).
     */
    public boolean preparable() {
        return etat.preparable() || etat == EtatPaiement.REMBOURSE && tenuLe == null;
    }

    public Paiement enCours(Instant le) {
        exiger(etat == EtatPaiement.PREPARE, "en cours");
        return copie(EtatPaiement.EN_COURS, sequestreId, null, le, tenuLe, libereLe, rembourseLe);
    }

    public Paiement tenu(String sequestre, Instant le) {
        exiger(etat == EtatPaiement.EN_COURS, "tenu");
        if (sequestre == null || sequestre.isBlank()) {
            throw new IllegalArgumentException("Identifiant de séquestre manquant.");
        }
        return copie(EtatPaiement.TENU, sequestre, null, enCoursDepuis, le, libereLe, rembourseLe);
    }

    /** Aucun argent n'a été bloqué : la commande redevient payable. */
    public Paiement abandonne(String raison) {
        exiger(etat == EtatPaiement.EN_COURS, "abandonné");
        return copie(EtatPaiement.ABANDONNE, null, raison, enCoursDepuis, tenuLe, libereLe, rembourseLe);
    }

    /** Vérification réussie : la libération est décidée (avant l'appel au Kernel). */
    public Paiement liberation() {
        exiger(etat == EtatPaiement.TENU, "en libération");
        return copie(EtatPaiement.LIBERATION, sequestreId, motif, enCoursDepuis, tenuLe, libereLe, rembourseLe);
    }

    public Paiement libere(Instant le) {
        exiger(etat == EtatPaiement.LIBERATION, "libéré");
        return copie(EtatPaiement.LIBERE, sequestreId, motif, enCoursDepuis, tenuLe, le, rembourseLe);
    }

    /** Doublon ou cours indisponible : le remboursement est décidé (avant l'appel au Kernel). */
    public Paiement remboursement(String raison) {
        exiger(etat == EtatPaiement.TENU, "en remboursement");
        return copie(EtatPaiement.REMBOURSEMENT, sequestreId, raison, enCoursDepuis, tenuLe, libereLe, rembourseLe);
    }

    /**
     * Séquestre trouvé mais refusé (montant ou parts discordants), ou trouvé après l'abandon de la
     * tentative : il n'est jamais tenu, il est rendu avec le motif PANNE ; la commande redeviendra payable.
     */
    public Paiement aRendreSansTenue(String sequestre) {
        exiger(etat == EtatPaiement.EN_COURS || etat == EtatPaiement.ABANDONNE, "à rendre");
        return copie(EtatPaiement.REMBOURSEMENT, sequestre, PANNE, enCoursDepuis, tenuLe, libereLe, rembourseLe);
    }

    /**
     * Remboursement décidé par un administrateur pour un séquestre bloqué, avant libération seulement
     * (tenu, ou en libération sans release accepté).
     */
    public Paiement remboursementParAdministrateur() {
        exiger(etat == EtatPaiement.TENU || etat == EtatPaiement.LIBERATION, "remboursé par un administrateur");
        return copie(EtatPaiement.REMBOURSEMENT, sequestreId, PANNE, enCoursDepuis, tenuLe, libereLe, rembourseLe);
    }

    public Paiement rembourse(Instant le) {
        exiger(etat == EtatPaiement.REMBOURSEMENT, "remboursé");
        return copie(EtatPaiement.REMBOURSE, sequestreId, motif, enCoursDepuis, tenuLe, libereLe, le);
    }

    private Paiement copie(EtatPaiement cible, String sequestre, String raison, Instant enCours, Instant tenu,
            Instant libere, Instant rembourse) {
        return new Paiement(id, commandeId, acheteurId, vendeurId, organisationVendeur, parts, portefeuilles, cible,
                sequestre, raison, creeLe, enCours, tenu, libere, rembourse);
    }

    private void exiger(boolean condition, String cible) {
        if (!condition) {
            throw new TransitionInterditeException("Un paiement " + etat + " ne peut pas devenir " + cible + ".");
        }
    }
}
