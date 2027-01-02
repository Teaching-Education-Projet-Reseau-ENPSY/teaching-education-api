package com.yowyob.teachingeducation.vente.application.port.in;

import reactor.core.publisher.Mono;

/**
 * Traitements différés du module vente, appelés par les tâches planifiées. Hors requête HTTP : ils
 * ne vérifient pas l'utilisateur courant.
 */
public interface TraiterPaiementsUseCase {

    /**
     * Rattrapage, filet de sécurité (la relecture se fait d'abord tout de suite, dans la requête de
     * l'acheteur, CU10 5a). Un paiement soumis depuis plus de 5 minutes est RELU au Kernel (GET du
     * séquestre, jamais de nouvelle demande de paiement) jusqu'à l'expiration de sa commande (tenu :
     * confirmation ; aucun séquestre : la commande redevient payable) ; un séquestre tenu, en
     * libération ou en remboursement est mené à son terme.
     */
    Mono<Long> rattraper();

    /** Expire les commandes en attente depuis plus de 24 heures (RNF-03). */
    Mono<Long> expirerCommandes();
}
