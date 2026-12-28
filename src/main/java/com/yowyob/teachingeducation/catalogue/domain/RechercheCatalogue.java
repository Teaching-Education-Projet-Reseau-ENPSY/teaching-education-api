package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Critères de recherche dans le catalogue PUBLIC (CU26, RF-APP-03). Tous facultatifs ; sans
 * critère, la liste complète des formations publiées. Un cours privé campus n'y figure jamais,
 * quels que soient les critères.
 *
 * @param texte     mots-clés, cherchés en plein texte (français) dans le titre et la description
 * @param langue    code de deux lettres
 * @param diffusion PUBLIC_GRATUIT ou PUBLIC_PAYANT
 * @param categorie égalité sans tenir compte de la casse (TE-09-05)
 * @param niveau    niveau de la formation (TE-09-05)
 * @param auteurId  formations d'un auteur : son profil public (TE-09-09)
 * @param reconnue  {@code true} : formations reconnues seulement (justificatifs acceptés, CU26)
 * @param certifiante {@code true} : formations dont la version publiée délivre attestation ou certificat
 * @param institutionId formations certifiées par cette institution (TE-09-07)
 */
public record RechercheCatalogue(String texte, String langue, ModeDiffusion diffusion, String categorie,
        Niveau niveau, String auteurId, Boolean reconnue, Boolean certifiante, java.util.UUID institutionId) {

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
        categorie = categorie == null || categorie.isBlank() ? null : categorie.strip().replaceAll("\\s+", " ");
        if (categorie != null && categorie.length() > VersionCours.CATEGORIE_MAX) {
            throw new IllegalArgumentException("La catégorie fait au plus " + VersionCours.CATEGORIE_MAX + " caractères.");
        }
        auteurId = auteurId == null || auteurId.isBlank() ? null : auteurId.strip();
        if (auteurId != null && auteurId.length() > 64) {
            throw new IllegalArgumentException("Identifiant d'auteur invalide.");
        }
    }

    public RechercheCatalogue(String texte, String langue, ModeDiffusion diffusion, String categorie, Niveau niveau,
            String auteurId, Boolean reconnue) {
        this(texte, langue, diffusion, categorie, niveau, auteurId, reconnue, null, null);
    }

    public RechercheCatalogue(String texte, String langue, ModeDiffusion diffusion, String categorie, Niveau niveau,
            String auteurId) {
        this(texte, langue, diffusion, categorie, niveau, auteurId, null);
    }

    /** Texte, langue et diffusion seulement. */
    public RechercheCatalogue(String texte, String langue, ModeDiffusion diffusion) {
        this(texte, langue, diffusion, null, null, null);
    }

    public static RechercheCatalogue toutes() {
        return new RechercheCatalogue(null, null, null);
    }

    /** Les mêmes critères, limités à un auteur. */
    public RechercheCatalogue deAuteur(String auteur) {
        return new RechercheCatalogue(texte, langue, diffusion, categorie, niveau, auteur, reconnue, certifiante,
                institutionId);
    }
}
