package com.yowyob.teachingeducation.acces.domain;

/**
 * Conservation d'un paiement (modèle mathématique, propriété 4.2 et règle 3.3) :
 * M = f + C + somme des parts partenaires + Nv + R, où R est la part encore en avoir.
 * Aucun franc n'apparaît ni ne disparaît ; tous les termes sont positifs ou nuls.
 */
public final class ConservationFlux {

    private ConservationFlux() {
    }

    public static boolean verifier(long montant, long frais, long commission, long partsPartenaires,
            long vendeur, long avoir) {
        if (montant < 0 || frais < 0 || commission < 0 || partsPartenaires < 0 || vendeur < 0 || avoir < 0) {
            return false;
        }
        try {
            long somme = Math.addExact(Math.addExact(Math.addExact(frais, commission), partsPartenaires),
                    Math.addExact(vendeur, avoir));
            return somme == montant;
        } catch (ArithmeticException e) {
            return false;
        }
    }
}
