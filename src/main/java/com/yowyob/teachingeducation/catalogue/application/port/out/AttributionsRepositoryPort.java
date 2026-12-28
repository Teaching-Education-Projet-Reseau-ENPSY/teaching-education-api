package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Attributions des cours aux co-formateurs. */
public interface AttributionsRepositoryPort {

    /** Index unique : une seule attribution active par cours et co-formateur (409). */
    Mono<Attribution> inserer(Attribution attribution);

    /** Enregistre le retrait ; erreur de concurrence si l'attribution n'était plus active. */
    Mono<Attribution> enregistrerRetrait(Attribution attribution);

    Mono<Attribution> active(UUID coursId, String coFormateurId);

    Flux<Attribution> actives(UUID coursId);

    Flux<Attribution> activesDe(String coFormateurId);
}
