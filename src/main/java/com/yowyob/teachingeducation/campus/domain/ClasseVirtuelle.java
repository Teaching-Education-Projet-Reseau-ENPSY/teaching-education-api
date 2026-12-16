package com.yowyob.teachingeducation.campus.domain;

import java.time.Instant;
import java.util.UUID;

public record ClasseVirtuelle(
        UUID id,
        UUID institutionId,
        String nom,
        String anneeAcademique,
        boolean archivee,
        UUID programmeId,
        UUID matiereId,
        Instant creeLe) {

    public static final int NOM_MAX = 255;
    public static final int ANNEE_MAX = 50;

    public ClasseVirtuelle {
        if (id == null || institutionId == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution et date sont obligatoires.");
        }
        if (nom == null || nom.isBlank() || nom.length() > NOM_MAX) {
            throw new IllegalArgumentException("Le nom de la classe est obligatoire et fait au plus " + NOM_MAX + " caractères.");
        }
        if (anneeAcademique == null || anneeAcademique.isBlank() || anneeAcademique.length() > ANNEE_MAX) {
            throw new IllegalArgumentException("L'année académique est obligatoire et fait au plus " + ANNEE_MAX + " caractères.");
        }
    }

    public static ClasseVirtuelle nouvelle(
            UUID institutionId, String nom, String anneeAcademique, UUID programmeId, UUID matiereId) {
        return new ClasseVirtuelle(
                UUID.randomUUID(),
                institutionId,
                nom == null ? null : nom.trim(),
                anneeAcademique == null ? null : anneeAcademique.trim(),
                false,
                programmeId,
                matiereId,
                Instant.now());
    }

    public ClasseVirtuelle archiver() {
        return new ClasseVirtuelle(id, institutionId, nom, anneeAcademique, true, programmeId, matiereId, creeLe);
    }
}