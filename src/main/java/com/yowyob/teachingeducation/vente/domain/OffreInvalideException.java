package com.yowyob.teachingeducation.vente.domain;

import java.util.List;

/**
 * L'offre d'un vendeur ne respecte pas les contraintes de la tarification dégressive
 * (modèle mathématique, définition 2.1). Le service la traduit en {@code RegleMetier} (422) avec
 * le premier code de {@link #codes()}.
 */
public class OffreInvalideException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public static final String OFFRE_SANS_UNITE = "OFFRE_SANS_UNITE";
    public static final String UNITE_EN_DOUBLE = "UNITE_EN_DOUBLE";
    public static final String PRIX_UNITE_NEGATIF = "PRIX_UNITE_NEGATIF";
    public static final String OFFRE_GRATUITE = "OFFRE_GRATUITE";
    public static final String PRIX_COMPLET_TROP_BAS = "PRIX_COMPLET_TROP_BAS";
    public static final String PRIX_COMPLET_TROP_HAUT = "PRIX_COMPLET_TROP_HAUT";
    public static final String UNITE_PLUS_CHERE_QUE_LE_COURS = "UNITE_PLUS_CHERE_QUE_LE_COURS";
    public static final String UNITES_DU_COURS = "UNITES_DU_COURS";
    public static final String PRIX_TROP_ELEVE = "PRIX_TROP_ELEVE";
    public static final String APERCU_HORS_COURS = "APERCU_HORS_COURS";

    private final List<String> codes;

    public OffreInvalideException(String code, String message) {
        this(List.of(code), message);
    }

    public OffreInvalideException(List<String> codes, String message) {
        super(message);
        this.codes = List.copyOf(codes);
    }

    /** Codes stables, en MAJUSCULES_SOULIGNÉES, testés par le frontend. */
    public List<String> codes() {
        return codes;
    }
}
