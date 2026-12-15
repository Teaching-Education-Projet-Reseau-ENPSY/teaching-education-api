package com.yowyob.teachingeducation.shared.evenement;

import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Lecture de l'état de la boîte d'envoi, pour l'administration (M9) et les tests. */
public interface SupervisionEvenements {

    record EvenementEnEchec(UUID id, String type, String cleIdempotence, int tentatives, String derniereErreur) {
    }

    Mono<Long> compterEnAttente();

    Flux<EvenementEnEchec> enEchec(int limite);

    /** Remet un événement en échec dans la file (après correction de la cause). */
    Mono<Boolean> relancer(UUID evenementId);
}
