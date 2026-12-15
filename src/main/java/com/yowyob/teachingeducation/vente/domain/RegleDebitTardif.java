package com.yowyob.teachingeducation.vente.domain;

/**
 * Règle 3.3 du modèle mathématique : un débit confirmé que la commande ne peut plus honorer telle
 * quelle (expirée, et achat payé entre-temps sur le même cours) n'est jamais ignoré ni rendu. Il est honoré, ou porté à l'avoir de l'apprenant (commande compensée). Le choix est
 * déterministe, donc une confirmation rejouée donne toujours la même décision.
 */
public final class RegleDebitTardif {

    public enum Decision { HONORER, COMPENSER }

    private RegleDebitTardif() {
    }

    /**
     * @param droitsModifies      un autre achat de l'apprenant a été payé, depuis le devis, sur un cours
     *                            de la commande : son prix figé n'est plus juste. Plus strict que « une
     *                            unité est déjà détenue », ce test garde le total payé égal à V̄(X) et
     *                            donc plafonné au prix du cours complet
     * @param offresPubliees      tous les cours de la commande sont encore publiés
     * @param avoirReconstituable l'avoir que la commande utilisait est encore disponible (il a été
     *                            restitué à l'expiration)
     */
    public static Decision decider(boolean droitsModifies, boolean offresPubliees, boolean avoirReconstituable) {
        return !droitsModifies && offresPubliees && avoirReconstituable ? Decision.HONORER : Decision.COMPENSER;
    }
}
