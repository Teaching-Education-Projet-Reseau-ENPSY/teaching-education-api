package com.yowyob.teachingeducation.campus.domain;

import java.time.Instant;
import java.util.UUID;

public record Programme(
        UUID id,
        UUID institutionId,
        UUID programmeOrigineId,
        String intitule,
        String annee,
        int version,
        EtatProgramme etat,
        Instant creeLe) {

    public static final int INTITULE_MAX = 255;
    public static final int ANNEE_MAX = 50;

    public Programme {
        if (id == null || institutionId == null || etat == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, état et date sont obligatoires.");
        }
        if (intitule == null || intitule.isBlank() || intitule.length() > INTITULE_MAX) {
            throw new IllegalArgumentException("L'intitulé est obligatoire et fait au plus " + INTITULE_MAX + " caractères.");
        }
        if (annee == null || annee.isBlank() || annee.length() > ANNEE_MAX) {
            throw new IllegalArgumentException("L'année est obligatoire et fait au plus " + ANNEE_MAX + " caractères.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version doit être supérieure ou égale à 1.");
        }
    }

    public static Programme nouveau(UUID institutionId, String intitule, String annee) {
        return new Programme(
                UUID.randomUUID(),
                institutionId,
                null,
                intitule == null ? null : intitule.trim(),
                annee == null ? null : annee.trim(),
                1,
                EtatProgramme.BROUILLON,
                Instant.now());
    }

    public UUID origineEffective() {
        return programmeOrigineId == null ? id : programmeOrigineId;
    }

    public Programme publier() {
        if (etat == EtatProgramme.ARCHIVE) {
            throw new IllegalStateException("Un programme archivé ne peut pas être publié.");
        }
        return new Programme(id, institutionId, programmeOrigineId, intitule, annee, version, EtatProgramme.PUBLIE, creeLe);
    }

    public Programme nouvelleVersion(String nouvelIntitule, String nouvelleAnnee) {
        return new Programme(
                UUID.randomUUID(),
                institutionId,
                origineEffective(),
                nouvelIntitule == null ? intitule : nouvelIntitule.trim(),
                nouvelleAnnee == null ? annee : nouvelleAnnee.trim(),
                version + 1,
                EtatProgramme.BROUILLON,
                Instant.now());
    }
}