package com.yowyob.teachingeducation.exemple.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Mémo interne d'une institution. Les règles de validité sont ici, dans le domaine : elles
 * s'appliquent quel que soit le point d'entrée (API, import, tâche planifiée).
 */
public record Memo(UUID id, UUID institutionId, String titre, String contenu, String auteurId, Instant creeLe) {

    public static final int TITRE_MAX = 120;
    public static final int CONTENU_MAX = 2000;

    public Memo {
        if (id == null || institutionId == null || auteurId == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, auteur et date sont obligatoires.");
        }
        if (titre == null || titre.isBlank() || titre.length() > TITRE_MAX) {
            throw new IllegalArgumentException("Le titre est obligatoire et fait au plus " + TITRE_MAX + " caractères.");
        }
        if (contenu == null || contenu.length() > CONTENU_MAX) {
            throw new IllegalArgumentException("Le contenu fait au plus " + CONTENU_MAX + " caractères.");
        }
    }

    public static Memo nouveau(UUID institutionId, String titre, String contenu, String auteurId) {
        return new Memo(UUID.randomUUID(), institutionId, titre == null ? null : titre.trim(),
                contenu == null ? "" : contenu.trim(), auteurId, Instant.now());
    }

    public boolean estDe(String utilisateurId) {
        return auteurId.equals(utilisateurId);
    }
}
