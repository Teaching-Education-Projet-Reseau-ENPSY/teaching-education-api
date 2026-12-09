package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;

public record ParametrePlateforme(String cle, String valeur, Instant modifieLe) {

    public static final int CLE_MAX = 80;
    public static final int VALEUR_MAX = 2000;

    public ParametrePlateforme {
        if (cle == null || cle.isBlank() || cle.length() > CLE_MAX) {
            throw new IllegalArgumentException("Clé obligatoire, au plus " + CLE_MAX + " caractères.");
        }
        if (valeur == null || valeur.length() > VALEUR_MAX) {
            throw new IllegalArgumentException("Valeur au plus " + VALEUR_MAX + " caractères.");
        }
        if (modifieLe == null) {
            throw new IllegalArgumentException("Date obligatoire.");
        }
    }

    public static ParametrePlateforme de(String cle, String valeur) {
        return new ParametrePlateforme(cle.trim(), valeur == null ? "" : valeur, Instant.now());
    }
}
