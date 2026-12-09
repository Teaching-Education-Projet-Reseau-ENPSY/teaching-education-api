package com.yowyob.teachingeducation.plateforme.domain;

import java.math.BigDecimal;

/** Paramètres typés de la plateforme (CU52). Pas de clés libres. */
public enum CleParametre {
    COMMISSION_POURCENT,
    SEUIL_VERSEMENT_XAF;

    public void valider(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException("La valeur du paramètre est obligatoire.");
        }
        if (this == COMMISSION_POURCENT) {
            BigDecimal n = new BigDecimal(valeur.trim());
            if (n.compareTo(BigDecimal.ZERO) < 0 || n.compareTo(new BigDecimal("100")) > 0) {
                throw new IllegalArgumentException("La commission est un pourcentage entre 0 et 100.");
            }
        } else {
            long n = Long.parseLong(valeur.trim());
            if (n <= 0) {
                throw new IllegalArgumentException("Le seuil de versement est un montant positif en FCFA.");
            }
        }
    }
}
