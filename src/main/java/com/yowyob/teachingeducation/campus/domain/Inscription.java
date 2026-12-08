package com.yowyob.teachingeducation.campus.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Inscription(
        UUID id,
        UUID institutionId,
        String etudiantId,
        UUID programmeId,
        LocalDate dateInscription,
        EtatInscription etat,
        Instant creeLe) {

    public Inscription {
        if (id == null || institutionId == null || programmeId == null || dateInscription == null || etat == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, programme, date et état sont obligatoires.");
        }
        if (etudiantId == null || etudiantId.isBlank() || etudiantId.length() > 64) {
            throw new IllegalArgumentException("L'identifiant étudiant Kernel est obligatoire (max 64 caractères).");
        }
    }

    public static Inscription nouvelle(UUID institutionId, String etudiantId, UUID programmeId) {
        return new Inscription(
                UUID.randomUUID(),
                institutionId,
                etudiantId == null ? null : etudiantId.trim(),
                programmeId,
                LocalDate.now(),
                EtatInscription.ACTIVE,
                Instant.now());
    }

    public Inscription changerEtat(EtatInscription nouvelEtat) {
        if (nouvelEtat == null) {
            throw new IllegalArgumentException("Le nouvel état est obligatoire.");
        }
        return new Inscription(id, institutionId, etudiantId, programmeId, dateInscription, nouvelEtat, creeLe);
    }
}