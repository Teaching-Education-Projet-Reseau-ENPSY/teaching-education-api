package com.yowyob.teachingeducation.campus.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Matiere(
        UUID id,
        UUID institutionId,
        UUID ueId,
        String formateurId,
        String intitule,
        BigDecimal coefficient,
        Instant creeLe) {

    public static final int INTITULE_MAX = 255;

    public Matiere {
        if (id == null || institutionId == null || ueId == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, UE et date sont obligatoires.");
        }
        if (intitule == null || intitule.isBlank() || intitule.length() > INTITULE_MAX) {
            throw new IllegalArgumentException("L'intitulé de matière est obligatoire et fait au plus " + INTITULE_MAX + " caractères.");
        }
        if (coefficient == null || coefficient.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le coefficient doit être strictement positif.");
        }
    }

    public static Matiere nouvelle(UUID institutionId, UUID ueId, String formateurId, String intitule, BigDecimal coefficient) {
        return new Matiere(
                UUID.randomUUID(),
                institutionId,
                ueId,
                (formateurId == null || formateurId.isBlank()) ? null : formateurId.trim(),
                intitule == null ? null : intitule.trim(),
                coefficient,
                Instant.now());
    }
}
