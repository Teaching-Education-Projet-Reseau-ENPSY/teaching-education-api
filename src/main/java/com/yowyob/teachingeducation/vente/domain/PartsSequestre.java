package com.yowyob.teachingeducation.vente.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Partage d'une vente entre le vendeur ({@code MERCHANT}) et la plateforme ({@code PLATFORM})
 * (docs/kernel/sequestre.md, étape 1) :
 *
 * <pre>
 *   PLATFORM = prix × taux de commission, arrondi à l'unité (XAF sans décimales, demi vers le haut)
 *   MERCHANT = prix − PLATFORM
 * </pre>
 *
 * Un montant nul (passage au cours complet déjà payé) se règle sans séquestre.
 *
 * <p>Les parts sont calculées une fois, à la préparation du paiement, puis FIGÉES : la même requête est
 * envoyée pour la demande du code et pour la mise en séquestre, et le séquestre les garde.
 */
public record PartsSequestre(long montant, long partVendeur, long partPlateforme, BigDecimal taux) {

    public PartsSequestre {
        if (montant < 0) {
            throw new IllegalArgumentException("Le montant d'un séquestre ne peut pas être négatif.");
        }
        if (partVendeur < 0 || partPlateforme < 0 || partVendeur + partPlateforme != montant) {
            throw new IllegalArgumentException("Les parts du séquestre doivent faire exactement le montant.");
        }
        if (taux == null || taux.signum() < 0 || taux.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("Le taux de commission est compris entre 0 et 1 (exclu).");
        }
    }

    /** Commande gratuite : rien à partager. */
    public static PartsSequestre aucune() {
        return new PartsSequestre(0, 0, 0, BigDecimal.ZERO);
    }

    /**
     * @param taux taux de commission de la plateforme, entre 0 (inclus) et 1 (exclu), par ex. 0.05
     */
    public static PartsSequestre calculer(long prix, BigDecimal taux) {
        if (taux == null || taux.signum() < 0 || taux.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("Le taux de commission est compris entre 0 et 1 (exclu).");
        }
        // BigDecimal exact, arrondi demi vers le haut ; jamais de double.
        long plateforme = BigDecimal.valueOf(prix).multiply(taux).setScale(0, RoundingMode.HALF_UP).longValueExact();
        return new PartsSequestre(prix, prix - plateforme, plateforme, taux);
    }
}
