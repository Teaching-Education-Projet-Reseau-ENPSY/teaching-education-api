package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Offre enregistrée par le vendeur (CU35) : prix de chaque unité et du cours complet. Elle est
 * versionnée : chaque modification des prix crée une nouvelle version ; les commandes passées
 * gardent leur prix figé.
 */
public record OffreVendeur(UUID coursId, String vendeurId, int version, long prixComplet, List<UniteTarifee> unites,
        Instant majLe) {

    public OffreVendeur {
        if (coursId == null || vendeurId == null || majLe == null) {
            throw new IllegalArgumentException("Offre incomplète.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version d'une offre commence à 1.");
        }
        unites = List.copyOf(unites);
        offre(coursId, unites, prixComplet);
    }

    private static Offre offre(UUID coursId, List<UniteTarifee> unites, long prixComplet) {
        return new Offre(coursId, unites, prixComplet);
    }

    /** Offre de tarification dégressive (contraintes vérifiées à la construction). */
    public Offre offre() {
        return offre(coursId, unites, prixComplet);
    }

    /**
     * Nouvelle version de l'offre pour ce cours : vérifie la définition 2.1 et que chaque unité du
     * cours publié a un prix, et seulement elles.
     */
    public static OffreVendeur fixer(CoursVendable cours, OffreVendeur precedente, List<UniteTarifee> unites,
            long prixComplet, Instant le) {
        Set<UUID> prixees = unites.stream().map(UniteTarifee::uniteId).collect(Collectors.toSet());
        if (!prixees.equals(cours.unites())) {
            throw new OffreInvalideException(OffreInvalideException.UNITES_DU_COURS,
                    "Fixez un prix pour chaque unité du cours, et seulement pour elles.");
        }
        int version = precedente == null ? 1 : precedente.version() + 1;
        return new OffreVendeur(cours.coursId(), cours.vendeurId(), version, prixComplet, unites, le);
    }

    /** L'offre couvre exactement les unités de la version publiée du cours. */
    public boolean couvre(CoursVendable cours) {
        return unites.stream().map(UniteTarifee::uniteId).collect(Collectors.toSet()).equals(cours.unites());
    }
}
