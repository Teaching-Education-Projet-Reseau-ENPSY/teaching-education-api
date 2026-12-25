package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Une ligne de l'historique de revue d'un cours (TE-08-08) : qui a soumis, publié, refusé ou retiré
 * quelle version, quand, et pourquoi. L'historique ne se modifie pas : on y ajoute des lignes.
 *
 * @param numero  numéro de la version concernée
 * @param motif   obligatoire pour un refus ou un retrait, sinon {@code null}
 * @param acteurId identifiant Kernel de l'auteur (soumission) ou du modérateur (décision)
 */
public record Decision(UUID id, UUID coursId, int numero, Type type, String motif, String acteurId, Instant decideLe) {

    public enum Type {
        SOUMISE, PUBLIEE, REFUSEE, RETIREE
    }

    public Decision {
        if (id == null || coursId == null || type == null || acteurId == null || decideLe == null) {
            throw new IllegalArgumentException("Identifiants, type, acteur et date sont obligatoires.");
        }
        if ((type == Type.REFUSEE || type == Type.RETIREE) && (motif == null || motif.isBlank())) {
            throw new IllegalArgumentException("Un refus ou un retrait porte un motif.");
        }
    }

    public static Decision de(VersionCours version, Type type, String acteurId) {
        return new Decision(UUID.randomUUID(), version.coursId(), version.numero(), type,
                type == Type.REFUSEE || type == Type.RETIREE ? version.motifDecision() : null, acteurId,
                Instant.now());
    }
}
