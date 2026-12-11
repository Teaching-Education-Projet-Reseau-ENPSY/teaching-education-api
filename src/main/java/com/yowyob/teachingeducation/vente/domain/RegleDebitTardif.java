package com.yowyob.teachingeducation.vente.domain;

/**
 * Règle 3.3 du modèle mathématique : un débit confirmé que la commande ne peut plus honorer telle
 * quelle (expirée, ou unités entre-temps acquises par une autre commande) n'est jamais ignoré ni
 * rendu. Il est honoré, ou porté à l'avoir de l'apprenant (commande compensée). Le choix est
 * déterministe, donc une confirmation rejouée donne toujours la même décision.
 */
public final class RegleDebitTardif {

    public enum Decision { HONORER, COMPENSER }

    private RegleDebitTardif() {
    }

    /**
     * @param uneUniteDejaDetenue l'apprenant détient déjà une unité de la commande (autre commande payée)
     * @param offresPubliees      tous les cours de la commande sont encore publiés
     * @param avoirReconstituable l'avoir que la commande utilisait est encore disponible (il a été
     *                            restitué à l'expiration)
     */
    public static Decision decider(boolean uneUniteDejaDetenue, boolean offresPubliees, boolean avoirReconstituable) {
        return !uneUniteDejaDetenue && offresPubliees && avoirReconstituable ? Decision.HONORER : Decision.COMPENSER;
    }
}
