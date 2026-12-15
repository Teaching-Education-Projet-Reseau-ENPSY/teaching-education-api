package com.yowyob.teachingeducation.vente.domain;

/**
 * Moyen de règlement d'une commande. MTN et Orange Money passent par le prestataire (core PAYMENT
 * du Kernel) ; AVOIR désigne une commande entièrement couverte par l'avoir de l'apprenant (règle
 * 3.3 du modèle mathématique), réglée sans appel au prestataire.
 */
public enum Operateur {
    MTN, ORANGE, AVOIR;

    public boolean estMobileMoney() {
        return this != AVOIR;
    }
}
