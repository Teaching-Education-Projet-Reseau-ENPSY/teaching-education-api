package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Critères de recherche dans le catalogue PUBLIC (CU26, RF-APP-03). Tous facultatifs ; sans
 * critère, la liste complète des formations publiées. Un cours privé campus n'y figure jamais,
 * quels que soient les critères.
 *
 * @param texte     mots-clés, cherchés en plein texte (français) dans le titre et la description
 * @param langue    code de deux lettres
 * @param diffusion PUBLIC_GRATUIT ou PUBLIC_PAYANT
 */
public record RechercheCatalogue(String texte, String langue, ModeDiffusion diffusion) {

    public static final int TEXTE_MAX = 200;

    public RechercheCatalogue {
        texte = texte == null || texte.isBlank() ? null : texte.strip();
        if (texte != null && texte.length() > TEXTE_MAX) {
            throw new IllegalArgumentException("La recherche fait au plus " + TEXTE_MAX + " caractères.");
        }
        langue = langue == null || langue.isBlank() ? null : langue.strip();
        if (langue != null && !langue.matches("[a-z]{2}")) {
            throw new IllegalArgumentException("La langue est un code de deux lettres minuscules (fr, en…).");
        }
        if (diffusion == ModeDiffusion.PRIVE_CAMPUS) {
            throw new IllegalArgumentException("Le catalogue public ne contient que des formations publiques.");
        }
    }

    public static RechercheCatalogue toutes() {
        return new RechercheCatalogue(null, null, null);
    }
}
