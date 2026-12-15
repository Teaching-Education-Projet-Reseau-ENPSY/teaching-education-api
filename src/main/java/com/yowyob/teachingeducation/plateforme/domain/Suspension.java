package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;
import java.util.UUID;

public record Suspension(UUID id, String utilisateurId, String motif, String auteurId, Instant debut, Instant fin) {

    public static final int MOTIF_MAX = 500;

    public Suspension {
        if (id == null || utilisateurId == null || utilisateurId.isBlank() || auteurId == null || debut == null) {
            throw new IllegalArgumentException("Utilisateur, auteur et début sont obligatoires.");
        }
        if (motif == null || motif.isBlank() || motif.length() > MOTIF_MAX) {
            throw new IllegalArgumentException("Le motif est obligatoire et fait au plus " + MOTIF_MAX + " caractères.");
        }
        if (fin != null && !fin.isAfter(debut)) {
            throw new IllegalArgumentException("La fin doit être postérieure au début.");
        }
    }

    public static Suspension nouvelle(String utilisateurId, String motif, String auteurId) {
        return new Suspension(UUID.randomUUID(), utilisateurId, motif.trim(), auteurId, Instant.now(), null);
    }

    public Suspension lever() {
        return new Suspension(id, utilisateurId, motif, auteurId, debut, Instant.now());
    }

    public boolean estActive() {
        return fin == null;
    }
}
