package com.yowyob.teachingeducation.plateforme.domain;

import java.util.Locale;
import java.util.Set;

/** Usage métier d'un fichier : détermine la taille max et les types MIME admis (RF-STO-01). */
public enum UsageFichier {
    JUSTIFICATIF(10 * 1024 * 1024, Set.of("application/pdf", "image/jpeg", "image/png")),
    RESSOURCE_CAMPUS(50 * 1024 * 1024,
            Set.of("application/pdf", "image/jpeg", "image/png", "video/mp4",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document")),
    CONTENU(500 * 1024 * 1024, Set.of("application/pdf", "image/jpeg", "image/png", "video/mp4",
            "audio/mpeg", "audio/mp4")),
    AVATAR(2 * 1024 * 1024, Set.of("image/jpeg", "image/png", "image/webp"));

    private final long tailleMaxOctets;
    private final Set<String> typesMime;

    UsageFichier(long tailleMaxOctets, Set<String> typesMime) {
        this.tailleMaxOctets = tailleMaxOctets;
        this.typesMime = typesMime;
    }

    public long tailleMaxOctets() {
        return tailleMaxOctets;
    }

    public Set<String> typesMime() {
        return typesMime;
    }

    public void verifier(String typeMime, long tailleOctets) {
        if (typeMime == null || typeMime.isBlank()) {
            throw new IllegalArgumentException("Le type MIME est obligatoire.");
        }
        String normalise = typeMime.trim().toLowerCase(Locale.ROOT);
        if (!typesMime.contains(normalise)) {
            throw new IllegalArgumentException("Type MIME non admis pour " + name() + " : " + typeMime);
        }
        if (tailleOctets <= 0 || tailleOctets > tailleMaxOctets) {
            throw new IllegalArgumentException(
                    "La taille doit être entre 1 et " + tailleMaxOctets + " octets pour " + name() + ".");
        }
    }
}
