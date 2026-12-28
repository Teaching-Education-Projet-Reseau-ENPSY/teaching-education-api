package com.yowyob.teachingeducation.catalogue.domain;

/** Validation commune des textes saisis ; les erreurs sont des {@link IllegalArgumentException} (400). */
final class Textes {

    private Textes() {
    }

    static String obligatoire(String valeur, int max, String libelle) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException(libelle + " est obligatoire.");
        }
        String net = valeur.strip();
        if (net.length() > max) {
            throw new IllegalArgumentException(libelle + " fait au plus " + max + " caractères.");
        }
        return net;
    }

    /** Texte facultatif : {@code null} devient la chaîne vide. */
    static String facultatif(String valeur, int max, String libelle) {
        if (valeur == null) {
            return "";
        }
        String net = valeur.strip();
        if (net.length() > max) {
            throw new IllegalArgumentException(libelle + " fait au plus " + max + " caractères.");
        }
        return net;
    }
}
