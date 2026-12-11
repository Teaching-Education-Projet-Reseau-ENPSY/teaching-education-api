package com.yowyob.teachingeducation.vente.domain;

/**
 * Le panier soumis au calcul du prix est incohérent avec l'offre ou avec ce que l'apprenant
 * détient déjà. Le service la traduit en {@code RequeteInvalide} (400) ou {@code RegleMetier}
 * (422) selon le code.
 */
public class PanierInvalideException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public static final String UNITE_INCONNUE = "UNITE_INCONNUE";
    public static final String UNITE_DEJA_DETENUE = "UNITE_DEJA_DETENUE";

    private final String code;

    public PanierInvalideException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
