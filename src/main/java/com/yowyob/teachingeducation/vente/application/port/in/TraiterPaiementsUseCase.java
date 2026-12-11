package com.yowyob.teachingeducation.vente.application.port.in;

import reactor.core.publisher.Mono;

/**
 * Traitements différés du module vente, appelés par les tâches planifiées. Hors requête HTTP : ils
 * ne vérifient pas l'utilisateur courant.
 */
public interface TraiterPaiementsUseCase {

    /** Rapprochement : interroge le prestataire pour chaque paiement en cours (toutes les 15 min). */
    Mono<Long> rapprocher();

    /** Expire les commandes en attente depuis plus de 24 heures (RNF-03). */
    Mono<Long> expirerCommandes();
}
