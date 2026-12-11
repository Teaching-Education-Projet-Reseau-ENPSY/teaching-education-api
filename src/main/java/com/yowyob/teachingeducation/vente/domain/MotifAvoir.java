package com.yowyob.teachingeducation.vente.domain;

/**
 * Mouvements de l'avoir d'un apprenant (règle 3.3). L'avoir n'est jamais versé en argent : il est
 * seulement déduit de ses commandes suivantes, sur n'importe quel cours.
 */
public enum MotifAvoir {
    /** Crédit : débit confirmé que la commande ne peut plus honorer (commande compensée). */
    DEBIT_NON_HONORE(1),
    /** Débit : avoir déduit du prix d'une commande à sa création. */
    UTILISATION(-1),
    /** Crédit : avoir rendu disponible quand la commande qui l'utilisait échoue ou expire. */
    RESTITUTION(1),
    /** Débit : avoir repris quand une commande expirée est finalement honorée. */
    REPRISE(-1);

    private final int signe;

    MotifAvoir(int signe) {
        this.signe = signe;
    }

    /** +1 pour un crédit, −1 pour un débit. */
    public int signe() {
        return signe;
    }
}
