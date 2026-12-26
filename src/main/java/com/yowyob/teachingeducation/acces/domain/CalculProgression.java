package com.yowyob.teachingeducation.acces.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Progression d'un ensemble d'unités Z (modèle mathématique, définition 7.2) : moyenne pondérée
 * par les prix de base, ou moyenne simple si toutes les unités sont gratuites.
 */
public final class CalculProgression {

    private CalculProgression() {
    }

    /** Résultat entre 0 et 1, à 6 décimales ; 0 pour un ensemble vide. */
    public static BigDecimal moyennePonderee(List<UniteProgressee> unites) {
        if (unites.isEmpty()) {
            return BigDecimal.ZERO.setScale(6);
        }
        long totalPrix = 0;
        for (UniteProgressee u : unites) {
            totalPrix = Math.addExact(totalPrix, u.prixXaf());
        }
        BigDecimal somme = BigDecimal.ZERO;
        if (totalPrix == 0) {
            for (UniteProgressee u : unites) {
                somme = somme.add(u.progression());
            }
            return somme.divide(BigDecimal.valueOf(unites.size()), 6, RoundingMode.HALF_EVEN);
        }
        for (UniteProgressee u : unites) {
            somme = somme.add(u.progression().multiply(BigDecimal.valueOf(u.prixXaf())));
        }
        return somme.divide(BigDecimal.valueOf(totalPrix), 6, RoundingMode.HALF_EVEN);
    }
}
