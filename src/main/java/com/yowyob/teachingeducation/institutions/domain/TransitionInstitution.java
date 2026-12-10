package com.yowyob.teachingeducation.institutions.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Entrée immuable du journal des décisions et transitions d'état d'une institution (CU04, CU05).
 */
public record TransitionInstitution(
        UUID id,
        UUID institutionId,
        EtatInstitution etatPrecedent,
        EtatInstitution nouvelEtat,
        String action,
        String motif,
        String auteurId,
        Instant creeLe) {

    public static TransitionInstitution de(
            UUID institutionId,
            EtatInstitution etatPrecedent,
            EtatInstitution nouvelEtat,
            String action,
            String motif,
            String auteurId) {
        if (institutionId == null || nouvelEtat == null || action == null || action.isBlank()
                || auteurId == null || auteurId.isBlank()) {
            throw new IllegalArgumentException("Les informations de traçabilité de la transition sont incomplètes.");
        }
        return new TransitionInstitution(
                UUID.randomUUID(),
                institutionId,
                etatPrecedent,
                nouvelEtat,
                action,
                motif == null || motif.isBlank() ? null : motif.trim(),
                auteurId,
                Instant.now());
    }
}
