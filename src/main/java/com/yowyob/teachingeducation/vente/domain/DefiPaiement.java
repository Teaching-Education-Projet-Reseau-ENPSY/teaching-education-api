package com.yowyob.teachingeducation.vente.domain;

/**
 * Réponse de {@code POST /api/payments/escrows/challenge} : Yowyob a envoyé un code à l'acheteur.
 *
 * @param jeton         {@code challengeToken}, à renvoyer avec le code
 * @param expireDansSec durée de validité du code, si le Kernel la donne
 * @param apercuCode    indice sur le code ({@code codePreview}), si le Kernel le donne
 */
public record DefiPaiement(String jeton, Long expireDansSec, String apercuCode) {

    public DefiPaiement {
        if (jeton == null || jeton.isBlank()) {
            throw new IllegalArgumentException("Le Kernel n'a pas renvoyé de challengeToken.");
        }
    }
}
