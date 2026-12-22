package com.yowyob.teachingeducation.campus.domain;

import java.time.Instant;
import java.util.UUID;

public record UniteEnseignement(
        UUID id,
        UUID institutionId,
        UUID programmeId,
        String code,
        String intitule,
        int credits,
        Instant creeLe) {

    public static final int CODE_MAX = 50;
    public static final int INTITULE_MAX = 255;

    public UniteEnseignement {
        if (id == null || institutionId == null || programmeId == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, programme et date sont obligatoires.");
        }
        if (code == null || code.isBlank() || code.length() > CODE_MAX) {
            throw new IllegalArgumentException("Le code UE est obligatoire et fait au plus " + CODE_MAX + " caractères.");
        }
        if (intitule == null || intitule.isBlank() || intitule.length() > INTITULE_MAX) {
            throw new IllegalArgumentException("L'intitulé UE est obligatoire et fait au plus " + INTITULE_MAX + " caractères.");
        }
        if (credits <= 0) {
            throw new IllegalArgumentException("Le nombre de crédits doit être strictement positif.");
        }
    }

    public static UniteEnseignement nouvelle(UUID institutionId, UUID programmeId, String code, String intitule, int credits) {
        return new UniteEnseignement(
                UUID.randomUUID(),
                institutionId,
                programmeId,
                code == null ? null : code.trim().toUpperCase(),
                intitule == null ? null : intitule.trim(),
                credits,
                Instant.now());
    }
}
