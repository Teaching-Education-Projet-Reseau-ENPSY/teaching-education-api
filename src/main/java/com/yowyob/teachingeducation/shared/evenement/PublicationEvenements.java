package com.yowyob.teachingeducation.shared.evenement;

import reactor.core.publisher.Mono;

/**
 * Publie un événement dans la boîte d'envoi.
 *
 * <p>À appeler <b>dans la même transaction</b> que le changement d'état (méthode de service
 * {@code @Transactional}) : si la transaction échoue, l'événement n'existe pas ; si elle réussit, il
 * sera livré à chaque abonné, même après un redémarrage.
 *
 * <p>Renvoie {@code true} si l'événement est enregistré, {@code false} s'il existait déjà avec la
 * même clé d'idempotence (publication rejouée, rien n'est fait).
 */
public interface PublicationEvenements {

    Mono<Boolean> publier(EvenementAPublier evenement);
}
