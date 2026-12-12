package com.yowyob.teachingeducation.catalogue.domain;

import java.util.UUID;

/**
 * Unité de cours : le plus petit morceau vendable et consultable (un chapitre vidéo, un document,
 * un quiz…).
 *
 * <p>{@code id} est STABLE d'une version du cours à la suivante : les droits d'accès (M8), la
 * progression et les achats (M7) désignent l'unité par cet identifiant, pas par la version.
 *
 * <p>{@code nombreElements} est le découpage mesuré par la progression (modèle mathématique,
 * chapitre 7) : pages d'un document, minutes d'une vidéo ou d'un audio, questions d'un quiz. Un
 * lien ou un texte compte pour un élément. Le prix n'est pas ici : il vit dans le module vente.
 *
 * @param ordre     position dans la section, à partir de 1
 * @param apercu    unité lisible gratuitement par un visiteur sans compte (RF-VTE-01)
 * @param contenu   absent tant que l'auteur n'a pas déposé le contenu ; obligatoire à la soumission
 */
public record Unite(UUID id, String titre, int ordre, TypeUnite type, boolean obligatoire, boolean telechargeable,
        boolean apercu, Integer nombreElements, Contenu contenu) {

    public static final int TITRE_MAX = 200;
    public static final int ELEMENTS_MAX = 100_000;

    /** Ce que l'auteur décrit d'une unité ; le contenu se dépose séparément. */
    public record Description(String titre, TypeUnite type, boolean obligatoire, boolean telechargeable,
            boolean apercu, Integer nombreElements) {
    }

    public Unite {
        if (id == null || type == null) {
            throw new IllegalArgumentException("L'identifiant et le type de l'unité sont obligatoires.");
        }
        titre = Textes.obligatoire(titre, TITRE_MAX, "Le titre de l'unité");
        if (ordre < 1) {
            throw new IllegalArgumentException("L'ordre d'une unité commence à 1.");
        }
        if (telechargeable && !type.estFichier()) {
            throw new IllegalArgumentException(
                    "Seules les unités de type fichier (vidéo, audio, document) peuvent être téléchargeables.");
        }
        if (apercu && type == TypeUnite.QUIZ) {
            throw new IllegalArgumentException("Un quiz ne peut pas être proposé en aperçu libre : ses réponses seraient exposées.");
        }
        if (nombreElements != null && (nombreElements < 1 || nombreElements > ELEMENTS_MAX)) {
            throw new IllegalArgumentException("Le nombre d'éléments est compris entre 1 et " + ELEMENTS_MAX + ".");
        }
        if (nombreElements == null && (type == TypeUnite.TEXTE || type == TypeUnite.LIEN)) {
            nombreElements = 1;
        }
        if (contenu != null) {
            contenu.verifierPour(type);
        }
    }

    public static Unite nouvelle(Description d) {
        return new Unite(UUID.randomUUID(), d.titre(), 1, d.type(), d.obligatoire(), d.telechargeable(), d.apercu(),
                d.nombreElements(), null);
    }

    /** Change la description ; le type ne change pas tant que l'unité porte un contenu. */
    public Unite decrire(Description d) {
        if (d.type() != type && contenu != null) {
            throw new ViolationRegle("TYPE_INCOMPATIBLE_AVEC_LE_CONTENU",
                    "Retirez le contenu de l'unité avant de changer son type.");
        }
        return new Unite(id, d.titre(), ordre, d.type(), d.obligatoire(), d.telechargeable(), d.apercu(),
                d.nombreElements(), contenu);
    }

    /** {@code null} retire le contenu. */
    public Unite avecContenu(Contenu nouveau) {
        return new Unite(id, titre, ordre, type, obligatoire, telechargeable, apercu, nombreElements, nouveau);
    }

    public Unite avecOrdre(int nouvelOrdre) {
        return new Unite(id, titre, nouvelOrdre, type, obligatoire, telechargeable, apercu, nombreElements, contenu);
    }
}
