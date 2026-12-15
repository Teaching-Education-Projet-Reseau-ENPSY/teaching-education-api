package com.yowyob.teachingeducation.acces.application.port.in;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Applique aux droits la vie d'une inscription campus (événements de M4). Les événements peuvent
 * arriver en double ou dans le désordre : le résultat reste le même.
 */
public interface SuivreInscriptionUseCase {

    Mono<Void> creee(UUID inscriptionId, UUID institutionId, String etudiantId, UUID programmeVersionId);

    Mono<Void> retiree(UUID inscriptionId, UUID institutionId);

    Mono<Void> suspendue(UUID inscriptionId, UUID institutionId, Instant depuis);

    Mono<Void> reactivee(UUID inscriptionId, UUID institutionId, Instant depuis);
}
