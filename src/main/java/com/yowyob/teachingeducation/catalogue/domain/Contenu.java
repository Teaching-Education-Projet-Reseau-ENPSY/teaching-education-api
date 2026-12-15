package com.yowyob.teachingeducation.catalogue.domain;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Contenu d'une unité : EXACTEMENT une des trois formes, selon le type de l'unité.
 *
 * <ul>
 *   <li>{@code fichierId} : identifiant du fichier dans le Kernel (VIDEO, AUDIO, DOCUMENT). Le
 *       fichier est téléversé par le navigateur vers le Kernel ; on ne stocke que sa référence.
 *       Un fichier référencé par une version publiée ne doit JAMAIS être remplacé sur place :
 *       les acheteurs de cette version doivent retrouver ce qu'ils ont payé.</li>
 *   <li>{@code texte} : contenu rédigé (TEXTE) ou définition du quiz (QUIZ, format à fixer).</li>
 *   <li>{@code url} : lien externe (LIEN), http ou https uniquement.</li>
 * </ul>
 */
public record Contenu(String fichierId, String texte, String url) {

    public static final int FICHIER_ID_MAX = 64;
    public static final int TEXTE_MAX = 50_000;
    public static final int URL_MAX = 2048;

    public Contenu {
        fichierId = nettoyer(fichierId);
        texte = nettoyer(texte);
        url = nettoyer(url);
        int renseignes = (fichierId != null ? 1 : 0) + (texte != null ? 1 : 0) + (url != null ? 1 : 0);
        if (renseignes != 1) {
            throw new IllegalArgumentException("Un contenu porte exactement une valeur : un fichier, un texte ou un lien.");
        }
        if (fichierId != null && fichierId.length() > FICHIER_ID_MAX) {
            throw new IllegalArgumentException("L'identifiant du fichier fait au plus " + FICHIER_ID_MAX + " caractères.");
        }
        if (texte != null && texte.length() > TEXTE_MAX) {
            throw new IllegalArgumentException("Le texte fait au plus " + TEXTE_MAX + " caractères.");
        }
        if (url != null) {
            verifierLien(url);
        }
    }

    public static Contenu deFichier(String fichierId) {
        return new Contenu(fichierId, null, null);
    }

    public static Contenu deTexte(String texte) {
        return new Contenu(null, texte, null);
    }

    public static Contenu deLien(String url) {
        return new Contenu(null, null, url);
    }

    /** Ce contenu est-il celui qu'attend ce type d'unité ? Sinon {@link IllegalArgumentException}. */
    public void verifierPour(TypeUnite type) {
        boolean conforme = switch (type) {
            case VIDEO, AUDIO, DOCUMENT -> fichierId != null;
            case TEXTE, QUIZ -> texte != null;
            case LIEN -> url != null;
        };
        if (!conforme) {
            throw new IllegalArgumentException("Une unité de type " + type + " attend " + type.contenuAttendu() + ".");
        }
    }

    private static String nettoyer(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.strip();
    }

    /** Seuls http et https : jamais javascript:, data:, file:… (le lien est ouvert par le navigateur). */
    private static void verifierLien(String url) {
        if (url.length() > URL_MAX) {
            throw new IllegalArgumentException("Le lien fait au plus " + URL_MAX + " caractères.");
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Le lien n'est pas une adresse valide.");
        }
        String schema = uri.getScheme();
        boolean web = schema != null && (schema.equalsIgnoreCase("http") || schema.equalsIgnoreCase("https"));
        if (!web || uri.getHost() == null) {
            throw new IllegalArgumentException("Le lien doit être une adresse http ou https.");
        }
    }
}
