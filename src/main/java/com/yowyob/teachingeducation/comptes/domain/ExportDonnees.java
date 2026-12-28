package com.yowyob.teachingeducation.comptes.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Demande d'export des données d'un compte public (CU02, étapes 3-4 ; schéma ExportReponse du
 * contrat comptes.yaml). EN_PREPARATION → PRET → EXPIRE ; ECHEC si la production échoue.
 *
 * @param disponibleJusquAu après cette date, l'archive est supprimée et l'export passe à EXPIRE
 */
public record ExportDonnees(UUID id, String utilisateurId, Etat etat, Instant demandeLe, Instant pretLe,
        Instant disponibleJusquAu, Long tailleOctets) {

    public enum Etat {
        EN_PREPARATION, PRET, ECHEC, EXPIRE
    }

    public ExportDonnees {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(etat, "etat");
        Objects.requireNonNull(demandeLe, "demandeLe");
        if (utilisateurId == null || utilisateurId.isBlank()) {
            throw new IllegalArgumentException("L'utilisateur est obligatoire.");
        }
        if (etat == Etat.PRET && (pretLe == null || disponibleJusquAu == null || tailleOctets == null)) {
            throw new IllegalArgumentException("Un export prêt a une date, une échéance et une taille.");
        }
        if (pretLe != null && pretLe.isBefore(demandeLe)) {
            throw new IllegalArgumentException("Un export ne peut être prêt avant sa demande.");
        }
    }

    public static ExportDonnees demande(String utilisateurId, Instant maintenant) {
        return new ExportDonnees(UUID.randomUUID(), utilisateurId, Etat.EN_PREPARATION, maintenant, null, null, null);
    }

    /** L'archive est rangée : elle reste disponible pendant {@code conservation}. */
    public ExportDonnees pret(Instant maintenant, Duration conservation, long tailleOctets) {
        if (etat != Etat.EN_PREPARATION) {
            throw new IllegalStateException("Seul un export en préparation peut devenir prêt.");
        }
        return new ExportDonnees(id, utilisateurId, Etat.PRET, demandeLe, maintenant, maintenant.plus(conservation),
                tailleOctets);
    }

    /** Vrai si l'archive ne doit plus être délivrée, même si la tâche de nettoyage n'est pas encore passée. */
    public boolean estExpire(Instant maintenant) {
        return etat == Etat.EXPIRE || (etat == Etat.PRET && !maintenant.isBefore(disponibleJusquAu));
    }
}
