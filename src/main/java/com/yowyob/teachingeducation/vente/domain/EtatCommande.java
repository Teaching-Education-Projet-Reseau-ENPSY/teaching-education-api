package com.yowyob.teachingeducation.vente.domain;

/**
 * États d'une commande (cahier de conception, figure 2.11).
 *
 * <pre>
 *   EN_ATTENTE ──confirmation──▶ PAYEE
 *   EN_ATTENTE ──refus ou annulation──▶ ECHOUEE
 *   EN_ATTENTE ──24 h sans confirmation──▶ EXPIREE
 *   EXPIREE ──confirmation tardive [unités non détenues, offre publiée]──▶ PAYEE
 *   EXPIREE ──confirmation tardive [sinon] / avoir──▶ COMPENSEE
 * </pre>
 */
public enum EtatCommande {
    EN_ATTENTE, PAYEE, ECHOUEE, EXPIREE, COMPENSEE;

    public boolean estFinal() {
        return this == PAYEE || this == ECHOUEE || this == COMPENSEE;
    }
}
