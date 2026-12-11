package com.yowyob.teachingeducation.acces.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Ce que le module acces doit savoir d'une unité de contenu (fourni par le module catalogue).
 *
 * @param institutionId nul pour un contenu public, renseigné pour un contenu privé campus
 * @param apercu        unité publique lisible sans droit (RF-VTE-01)
 * @param auteurId      auteur du cours, qui lit son propre contenu ; nul si inconnu
 */
public record UniteRef(String uniteId, String coursId, UUID institutionId, boolean apercu, String auteurId) {
    public UniteRef {
        Objects.requireNonNull(uniteId, "uniteId");
        Objects.requireNonNull(coursId, "coursId");
    }

    public boolean estCampus() {
        return institutionId != null;
    }
}
