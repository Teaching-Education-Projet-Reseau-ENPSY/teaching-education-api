package com.yowyob.teachingeducation.acces.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Progression d'un apprenant dans une unité (modèle mathématique, section 7.1).
 *
 * <p>L'unité est découpée en {@code nombreElements} éléments de même poids (pages, minutes ou
 * questions ; un lien ou un fichier compte pour un seul). Les éléments consommés forment un
 * ENSEMBLE : relire une page ne la compte pas deux fois. Un téléchargement accepté vaut 100 %.
 *
 * @param consommes numéros des éléments vus, de 1 à {@code nombreElements}
 */
public record ProgressionUnite(int nombreElements, Set<Integer> consommes, boolean telechargee) {

    public static final int ELEMENTS_MAX = 100_000;

    public ProgressionUnite {
        if (nombreElements < 1 || nombreElements > ELEMENTS_MAX) {
            throw new IllegalArgumentException(
                    "Le nombre d'éléments d'une unité va de 1 à " + ELEMENTS_MAX + " : " + nombreElements);
        }
        consommes = Set.copyOf(consommes);
        for (int element : consommes) {
            verifier(element, nombreElements);
        }
    }

    public static ProgressionUnite vide(int nombreElements) {
        return new ProgressionUnite(nombreElements, Set.of(), false);
    }

    /** Ajoute des éléments consommés. Un élément déjà vu ne change rien. */
    public ProgressionUnite avecElements(Collection<Integer> elements) {
        if (elements == null || elements.isEmpty()) {
            throw new IllegalArgumentException("Aucun élément consommé n'est indiqué");
        }
        Set<Integer> union = new HashSet<>(consommes);
        for (Integer element : elements) {
            if (element == null) {
                throw new IllegalArgumentException("Numéro d'élément manquant");
            }
            verifier(element, nombreElements);
            union.add(element);
        }
        return new ProgressionUnite(nombreElements, union, telechargee);
    }

    /** Téléchargement accepté par l'apprenant : la progression passe à 100 %. */
    public ProgressionUnite apresTelechargement() {
        return new ProgressionUnite(nombreElements, consommes, true);
    }

    public int elementsConsommes() {
        return telechargee ? nombreElements : consommes.size();
    }

    /** Valeur dans [0, 1], arrondie à 10 décimales. */
    public BigDecimal ratio() {
        return BigDecimal.valueOf(elementsConsommes())
                .divide(BigDecimal.valueOf(nombreElements), 10, RoundingMode.HALF_EVEN);
    }

    private static void verifier(int element, int nombreElements) {
        if (element < 1 || element > nombreElements) {
            throw new IllegalArgumentException(
                    "Élément " + element + " hors de l'unité (de 1 à " + nombreElements + ")");
        }
    }
}
