package com.yowyob.teachingeducation.plateforme.domain;

/**
 * Résultat de l'envoi d'un e-mail d'invitation (CU08).
 *
 * <p>M9 est sans état pour les invitations : il tente l'envoi avec retry borné sur les erreurs
 * transitoires et renvoie ce résultat à M3 (Arron). En cas d'échec définitif, M3 marque
 * l'invitation « envoi échoué » ; l'administrateur la renvoie avec un nouveau jeton qui invalide
 * l'ancien (exception 2a du CU08).</p>
 *
 * <ul>
 *   <li>{@link Succes} — le Kernel a accepté la livraison ; {@code kernelDeliveryId} permet
 *       le suivi.</li>
 *   <li>{@link Echec} — l'envoi a définitivement échoué après les tentatives ; M3 doit marquer
 *       l'invitation en échec. Une notification in-app a été envoyée à l'administrateur.</li>
 * </ul>
 */
public sealed interface ResultatEnvoiInvitation permits ResultatEnvoiInvitation.Succes, ResultatEnvoiInvitation.Echec {

    /**
     * L'e-mail a été accepté par le Kernel.
     *
     * @param kernelDeliveryId identifiant de livraison Kernel (pour le suivi)
     * @param recipientMasque  adresse masquée du destinataire (journaux sûrs)
     */
    record Succes(String kernelDeliveryId, String recipientMasque) implements ResultatEnvoiInvitation {
    }

    /**
     * L'envoi a définitivement échoué.
     *
     * @param recipientMasque adresse masquée du destinataire (journaux sûrs)
     * @param raisonSure      raison d'échec sans données sensibles
     */
    record Echec(String recipientMasque, String raisonSure) implements ResultatEnvoiInvitation {
    }
}
