package com.yowyob.teachingeducation.catalogue.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/** Regroupement ordonné d'unités. Son identifiant est propre à une version (recréé à la copie). */
public record Section(UUID id, String titre, int ordre, List<Unite> unites) {

    public static final int TITRE_MAX = 200;

    public Section {
        if (id == null) {
            throw new IllegalArgumentException("L'identifiant de la section est obligatoire.");
        }
        titre = Textes.obligatoire(titre, TITRE_MAX, "Le titre de la section");
        if (ordre < 1) {
            throw new IllegalArgumentException("L'ordre d'une section commence à 1.");
        }
        unites = List.copyOf(unites == null ? List.of() : unites);
    }

    public static Section nouvelle(String titre) {
        return new Section(UUID.randomUUID(), titre, 1, List.of());
    }

    public Section avecTitre(String nouveauTitre) {
        return new Section(id, nouveauTitre, ordre, unites);
    }

    public Section avecOrdre(int nouvelOrdre) {
        return new Section(id, titre, nouvelOrdre, unites);
    }

    /** Remplace les unités et les renumérote de 1 à n. */
    public Section avecUnites(List<Unite> nouvelles) {
        List<Unite> copie = new ArrayList<>(nouvelles);
        List<Unite> numerotees = IntStream.range(0, copie.size()).mapToObj(i -> copie.get(i).avecOrdre(i + 1)).toList();
        return new Section(id, titre, ordre, numerotees);
    }

    public Optional<Unite> unite(UUID uniteId) {
        return unites.stream().filter(u -> u.id().equals(uniteId)).findFirst();
    }
}
