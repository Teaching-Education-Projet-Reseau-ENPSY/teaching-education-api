package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Nature d'une unité de cours et forme de son contenu.
 *
 * <p>Les fichiers (vidéo, audio, document) sont stockés par le Kernel (core FILE) : l'unité ne
 * garde que l'identifiant du fichier. Le texte, le lien et la définition d'un quiz sont portés
 * par l'unité elle-même.
 */
public enum TypeUnite {
    VIDEO("un fichier", true),
    AUDIO("un fichier", true),
    DOCUMENT("un fichier", true),
    TEXTE("un texte", false),
    LIEN("un lien", false),
    QUIZ("un texte (la définition du quiz)", false);

    private final String contenuAttendu;
    private final boolean fichier;

    TypeUnite(String contenuAttendu, boolean fichier) {
        this.contenuAttendu = contenuAttendu;
        this.fichier = fichier;
    }

    /** Vrai si le contenu est un fichier du Kernel (seul cas où un téléchargement a un sens). */
    public boolean estFichier() {
        return fichier;
    }

    public String contenuAttendu() {
        return contenuAttendu;
    }
}
