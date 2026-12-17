package com.yowyob.teachingeducation.campus.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record RessourceClasse(
        UUID id,
        UUID institutionId,
        UUID classeId,
        String titre,
        TypeRessource type,
        EtatRessource etat,
        int version,
        LocalDate echeance,
        String fichierId,
        Instant creeLe) {

    public static final int TITRE_MAX = 255;

    public RessourceClasse {
        if (id == null || institutionId == null || classeId == null || type == null || etat == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, classe, type, état et date sont obligatoires.");
        }
        if (titre == null || titre.isBlank() || titre.length() > TITRE_MAX) {
            throw new IllegalArgumentException("Le titre est obligatoire et fait au plus " + TITRE_MAX + " caractères.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version doit être supérieure ou égale à 1.");
        }
    }

    public static RessourceClasse nouvelle(
            UUID institutionId, UUID classeId, String titre, TypeRessource type, LocalDate echeance, String fichierId) {
        return new RessourceClasse(
                UUID.randomUUID(),
                institutionId,
                classeId,
                titre == null ? null : titre.trim(),
                type,
                EtatRessource.BROUILLON,
                1,
                echeance,
                (fichierId == null || fichierId.isBlank()) ? null : fichierId.trim(),
                Instant.now());
    }

    public RessourceClasse publier() {
        return new RessourceClasse(id, institutionId, classeId, titre, type, EtatRessource.PUBLIEE, version, echeance, fichierId, creeLe);
    }
}
