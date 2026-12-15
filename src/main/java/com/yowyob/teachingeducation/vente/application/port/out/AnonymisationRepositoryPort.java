package com.yowyob.teachingeducation.vente.application.port.out;

import reactor.core.publisher.Mono;

/** Anonymisation des données de vente d'un compte supprimé (comptes.compte.supprime). */
public interface AnonymisationRepositoryPort {

    /** Une commande en attente ou un paiement en cours empêche l'anonymisation (débit possible). */
    Mono<Boolean> reglementEnCours(String acheteurId);

    /**
     * Remplace l'identifiant de l'acheteur par un alias anonyme dans les commandes, paiements,
     * factures et avoirs ; efface ses numéros, ses devis et ses réservations.
     */
    Mono<Void> anonymiser(String acheteurId, String alias);
}
