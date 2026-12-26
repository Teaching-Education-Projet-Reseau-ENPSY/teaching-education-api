package com.yowyob.teachingeducation.acces.domain;

import java.math.BigDecimal;
import java.util.Objects;

/** Une unité dans un calcul de progression : son prix de base et sa progression (entre 0 et 1). */
public record UniteProgressee(long prixXaf, BigDecimal progression) {
    public UniteProgressee {
        if (prixXaf < 0) {
            throw new IllegalArgumentException("Le prix d'une unité ne peut pas être négatif");
        }
        Objects.requireNonNull(progression, "progression");
        if (progression.signum() < 0 || progression.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("La progression d'une unité est comprise entre 0 et 1");
        }
    }
}
