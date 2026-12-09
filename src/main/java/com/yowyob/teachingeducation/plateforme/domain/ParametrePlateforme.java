package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;
import java.util.UUID;

public record ParametrePlateforme(UUID id, CleParametre cle, String valeur, Instant effetLe, String auteurId) {

    public ParametrePlateforme {
        if (id == null || cle == null || effetLe == null || auteurId == null) {
            throw new IllegalArgumentException("Clé, date d'effet et auteur sont obligatoires.");
        }
        cle.valider(valeur);
    }

    public static ParametrePlateforme de(CleParametre cle, String valeur, Instant effetLe, String auteurId) {
        return new ParametrePlateforme(UUID.randomUUID(), cle, valeur.trim(), effetLe == null ? Instant.now() : effetLe,
                auteurId);
    }
}
