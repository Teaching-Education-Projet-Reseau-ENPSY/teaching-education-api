package com.yowyob.teachingeducation.comptes.domain;

import java.time.Instant;

/**
 * Demande de suppression d'un compte public (CU02, 3a et 3a1). Une seule par utilisateur, jamais
 * effacée : elle sert à refuser les jetons d'un compte supprimé, que le Kernel ne sait ni supprimer
 * ni déconnecter (matrice K05c).
 *
 * <p>DIFFEREE (versement en cours) → EFFECTUEE. Une demande peut aussi être effectuée tout de suite.
 *
 * <p>Le Kernel n'offre pas encore de route pour supprimer un compte (matrice K05c, question posée à
 * Yowyob) : une suppression effectuée reste « à transmettre au Kernel » tant que
 * {@code transmiseKernelLe} est vide. C'est la demande consignée du contrat comptes.yaml, à envoyer
 * le jour où la route existera.
 */
public record SuppressionCompte(String utilisateurId, Etat etat, Motif motif, Instant demandeeLe,
        Instant effectueeLe, Instant transmiseKernelLe) {

    /** Valeur exacte que l'utilisateur doit saisir pour confirmer (contrat : SupprimerCompteRequete). */
    public static final String CONFIRMATION = "SUPPRIMER";

    public enum Etat { DIFFEREE, EFFECTUEE }

    public enum Motif { VERSEMENT_EN_COURS }

    public SuppressionCompte {
        if (utilisateurId == null || utilisateurId.isBlank() || utilisateurId.length() > Consentement.UTILISATEUR_MAX) {
            throw new IllegalArgumentException("L'utilisateur est obligatoire (identifiant Kernel).");
        }
        if (etat == null || demandeeLe == null) {
            throw new IllegalArgumentException("L'état et la date de la demande sont obligatoires.");
        }
        if (etat == Etat.DIFFEREE && (motif == null || effectueeLe != null)) {
            throw new IllegalArgumentException("Une suppression différée a un motif et pas encore de date d'exécution.");
        }
        if (etat == Etat.EFFECTUEE && effectueeLe == null) {
            throw new IllegalArgumentException("Une suppression effectuée a une date d'exécution.");
        }
        if (effectueeLe != null && effectueeLe.isBefore(demandeeLe)) {
            throw new IllegalArgumentException("La suppression ne peut pas précéder sa demande.");
        }
        if (transmiseKernelLe != null && (etat != Etat.EFFECTUEE || transmiseKernelLe.isBefore(effectueeLe))) {
            throw new IllegalArgumentException("Seule une suppression effectuée est transmise au Kernel, après son exécution.");
        }
    }

    /** Demande pas encore transmise au Kernel. */
    public SuppressionCompte(String utilisateurId, Etat etat, Motif motif, Instant demandeeLe, Instant effectueeLe) {
        this(utilisateurId, etat, motif, demandeeLe, effectueeLe, null);
    }

    public static SuppressionCompte differee(String utilisateurId, Motif motif, Instant maintenant) {
        return new SuppressionCompte(utilisateurId, Etat.DIFFEREE, motif, maintenant, null);
    }

    public static SuppressionCompte effectuee(String utilisateurId, Instant maintenant) {
        return new SuppressionCompte(utilisateurId, Etat.EFFECTUEE, null, maintenant, maintenant);
    }

    /** Exécute une demande différée ; sans effet si elle l'est déjà. Le motif du report est conservé. */
    public SuppressionCompte effectuer(Instant maintenant) {
        return estEffectuee() ? this : new SuppressionCompte(utilisateurId, Etat.EFFECTUEE, motif, demandeeLe, maintenant);
    }

    /** Effectuée chez nous, pas encore chez Yowyob (matrice K05c). */
    public boolean aTransmettreAuKernel() {
        return estEffectuee() && transmiseKernelLe == null;
    }

    /** Transmise au Kernel ; sans effet si elle l'est déjà. */
    public SuppressionCompte transmiseAuKernel(Instant maintenant) {
        if (!estEffectuee()) {
            throw new IllegalStateException("Une suppression différée ne se transmet pas au Kernel.");
        }
        return transmiseKernelLe != null ? this
                : new SuppressionCompte(utilisateurId, etat, motif, demandeeLe, effectueeLe, maintenant);
    }

    public boolean estEffectuee() {
        return etat == Etat.EFFECTUEE;
    }
}
