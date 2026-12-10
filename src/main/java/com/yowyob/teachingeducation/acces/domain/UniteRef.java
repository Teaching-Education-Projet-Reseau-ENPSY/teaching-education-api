package com.yowyob.teachingeducation.acces.domain;

import java.util.Objects;

/**
 * Ce que le module acces doit savoir d'une unité de contenu (fourni par le module catalogue).
 * {@code institutionId} est nul pour un contenu public, renseigné pour un contenu privé campus.
 */
public record UniteRef(String uniteId, String coursId, String institutionId) {
    public UniteRef {
        Objects.requireNonNull(uniteId, "uniteId");
        Objects.requireNonNull(coursId, "coursId");
    }

    public boolean estCampus() {
        return institutionId != null;
    }
}
