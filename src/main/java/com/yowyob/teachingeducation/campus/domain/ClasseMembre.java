package com.yowyob.teachingeducation.campus.domain;

import java.time.Instant;
import java.util.UUID;

public record ClasseMembre(
        UUID id,
        UUID institutionId,
        UUID classeId,
        String utilisateurId,
        RoleClasse role,
        Instant creeLe) {

    public ClasseMembre {
        if (id == null || institutionId == null || classeId == null || role == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, classe, rôle et date sont obligatoires.");
        }
        if (utilisateurId == null || utilisateurId.isBlank() || utilisateurId.length() > 64) {
            throw new IllegalArgumentException("L'identifiant utilisateur Kernel est obligatoire (max 64 caractères).");
        }
    }

    public static ClasseMembre nouveau(UUID institutionId, UUID classeId, String utilisateurId, RoleClasse role) {
        return new ClasseMembre(
                UUID.randomUUID(),
                institutionId,
                classeId,
                utilisateurId == null ? null : utilisateurId.trim(),
                role,
                Instant.now());
    }
}
