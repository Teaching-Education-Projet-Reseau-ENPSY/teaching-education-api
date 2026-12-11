package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Offre enregistrée par le vendeur (CU35, RF-VTE-01) : prix de chaque unité et du cours complet,
 * mode de vente et unités en aperçu public. Elle est versionnée : chaque modification crée une
 * nouvelle version ; les commandes passées gardent leur prix figé.
 *
 * @param apercus unités consultables gratuitement en aperçu (la lecture de l'aperçu est servie par le
 *                catalogue, M6) ; elles restent payantes à l'achat
 */
public record OffreVendeur(UUID coursId, String vendeurId, int version, long prixComplet, List<UniteTarifee> unites,
        ModeVente modeVente, Set<UUID> apercus, Instant majLe) {

    public OffreVendeur {
        if (coursId == null || vendeurId == null || majLe == null) {
            throw new IllegalArgumentException("Offre incomplète.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version d'une offre commence à 1.");
        }
        unites = List.copyOf(unites);
        modeVente = modeVente == null ? ModeVente.MIXTE : modeVente;
        apercus = apercus == null ? Set.of() : Set.copyOf(apercus);
        new Offre(coursId, unites, prixComplet);
        Set<UUID> ids = unites.stream().map(UniteTarifee::uniteId).collect(Collectors.toSet());
        if (!ids.containsAll(apercus)) {
            throw new OffreInvalideException(OffreInvalideException.APERCU_HORS_COURS,
                    "Une unité en aperçu n'appartient pas au cours.");
        }
    }

    /** Offre de tarification dégressive (contraintes vérifiées à la construction). */
    public Offre offre() {
        return new Offre(coursId, unites, prixComplet);
    }

    /**
     * Nouvelle version de l'offre pour ce cours : vérifie la définition 2.1 et que chaque unité du
     * cours publié a un prix, et seulement elles.
     */
    public static OffreVendeur fixer(CoursVendable cours, OffreVendeur precedente, List<UniteTarifee> unites,
            long prixComplet, ModeVente modeVente, Set<UUID> apercus, Instant le) {
        Set<UUID> prixees = unites.stream().map(UniteTarifee::uniteId).collect(Collectors.toSet());
        if (!prixees.equals(cours.unites())) {
            throw new OffreInvalideException(OffreInvalideException.UNITES_DU_COURS,
                    "Fixez un prix pour chaque unité du cours, et seulement pour elles.");
        }
        int version = precedente == null ? 1 : precedente.version() + 1;
        return new OffreVendeur(cours.coursId(), cours.vendeurId(), version, prixComplet, unites, modeVente, apercus,
                le);
    }

    /** L'offre couvre exactement les unités de la version publiée du cours. */
    public boolean couvre(CoursVendable cours) {
        return unites.stream().map(UniteTarifee::uniteId).collect(Collectors.toSet()).equals(cours.unites());
    }

    /**
     * Le mode de vente autorise-t-il cet article ?
     * <ul>
     *   <li>COMPLET : seul ce qui reste du cours s'achète, en une fois ;</li>
     *   <li>UNITES : pas d'article « cours complet » ;</li>
     *   <li>MIXTE : tout est permis.</li>
     * </ul>
     *
     * @throws PanierInvalideException {@code MODE_VENTE_COMPLET} ou {@code MODE_VENTE_UNITES}
     */
    public void verifierArticle(Set<UUID> panier, boolean coursComplet, Set<UUID> detenues) {
        if (modeVente == ModeVente.UNITES && coursComplet) {
            throw new PanierInvalideException(PanierInvalideException.MODE_VENTE_UNITES,
                    "Ce cours se vend à l'unité seulement.");
        }
        if (modeVente == ModeVente.COMPLET) {
            Set<UUID> restantes = new HashSet<>();
            unites.forEach(u -> restantes.add(u.uniteId()));
            restantes.removeAll(detenues);
            if (!panier.equals(restantes)) {
                throw new PanierInvalideException(PanierInvalideException.MODE_VENTE_COMPLET,
                        "Ce cours se vend en entier seulement.");
            }
        }
    }
}
