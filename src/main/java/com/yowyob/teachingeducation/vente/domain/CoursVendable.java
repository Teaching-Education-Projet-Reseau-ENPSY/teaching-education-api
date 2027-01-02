package com.yowyob.teachingeducation.vente.domain;

import java.util.Set;
import java.util.UUID;

/**
 * Ce que le module vente sait d'un cours du catalogue (M6), d'après les événements
 * {@code catalogue.cours.publie} et {@code catalogue.cours.retire} : son vendeur, sa version publiée
 * et ses unités. Le prix n'est pas porté par le catalogue : il appartient à l'{@link OffreVendeur}.
 *
 * @param institutionId institution du cours, ou nul pour un formateur indépendant : décide de
 *                      l'organisation Yowyob qui encaisse la vente
 */
public record CoursVendable(UUID coursId, String vendeurId, int version, boolean publie, Set<UUID> unites,
        UUID institutionId) {

    /** Cours d'un formateur indépendant. */
    public CoursVendable(UUID coursId, String vendeurId, int version, boolean publie, Set<UUID> unites) {
        this(coursId, vendeurId, version, publie, unites, null);
    }

    public CoursVendable {
        if (coursId == null || vendeurId == null || vendeurId.isBlank()) {
            throw new IllegalArgumentException("Le cours et son vendeur sont obligatoires.");
        }
        unites = unites == null ? Set.of() : Set.copyOf(unites);
    }

    public boolean estIndependant() {
        return institutionId == null;
    }

    public boolean estVenduPar(String utilisateurId) {
        return vendeurId.equals(utilisateurId);
    }
}
