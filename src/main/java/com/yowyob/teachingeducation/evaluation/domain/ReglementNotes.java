package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/**
 * Règlement de notes versionné pour une version de programme (D9).
 */
public record ReglementNotes(
        UUID id,
        UUID institutionId,
        UUID programmeVersionId,
        int version,
        BigDecimal seuilValidation,
        boolean compensationAutorisee,
        RegleRattrapage regleRattrapage,
        boolean absenceNonJustifieeVautZero,
        String creePar,
        Instant creeLe) {

    public static final BigDecimal SEUIL_DEFAUT = new BigDecimal("10.00");

    public ReglementNotes {
        if (id == null || institutionId == null || programmeVersionId == null || creePar == null || creeLe == null) {
            throw new IllegalArgumentException("Les identifiants, l'auteur et la date du règlement sont obligatoires.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version du règlement doit être au moins 1.");
        }
        if (seuilValidation == null || seuilValidation.compareTo(BigDecimal.ZERO) < 0
                || seuilValidation.compareTo(new BigDecimal("20")) > 0) {
            throw new IllegalArgumentException("Le seuil de validation doit être compris entre 0 et 20.");
        }
        seuilValidation = seuilValidation.setScale(2, RoundingMode.HALF_UP);
        if (regleRattrapage == null) {
            regleRattrapage = RegleRattrapage.MEILLEURE_NOTE;
        }
    }

    public static ReglementNotes parDefaut(UUID institutionId, UUID programmeVersionId) {
        return new ReglementNotes(UUID.randomUUID(), institutionId, programmeVersionId, 1,
                SEUIL_DEFAUT, false, RegleRattrapage.MEILLEURE_NOTE, true, "systeme", Instant.now());
    }

    public static ReglementNotes nouveau(
            UUID institutionId,
            UUID programmeVersionId,
            int version,
            BigDecimal seuilValidation,
            Boolean compensationAutorisee,
            RegleRattrapage regleRattrapage,
            Boolean absenceNonJustifieeVautZero,
            String creePar) {
        return new ReglementNotes(
                UUID.randomUUID(),
                institutionId,
                programmeVersionId,
                version,
                seuilValidation == null ? SEUIL_DEFAUT : seuilValidation,
                compensationAutorisee != null && compensationAutorisee,
                regleRattrapage == null ? RegleRattrapage.MEILLEURE_NOTE : regleRattrapage,
                absenceNonJustifieeVautZero == null || absenceNonJustifieeVautZero,
                creePar,
                Instant.now());
    }

    public enum RegleRattrapage {
        MEILLEURE_NOTE,
        REMPLACEMENT
    }
}
