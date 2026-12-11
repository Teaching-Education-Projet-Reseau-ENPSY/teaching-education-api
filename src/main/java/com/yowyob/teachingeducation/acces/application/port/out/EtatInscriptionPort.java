package com.yowyob.teachingeducation.acces.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Dernier état connu de chaque inscription, pour résister aux événements reçus dans le désordre. */
public interface EtatInscriptionPort {

    Mono<Etat> lire(UUID inscriptionId);

    Mono<Void> noterRetrait(UUID inscriptionId, UUID institutionId);

    /** Sans effet si un changement aussi récent ou plus récent a déjà été noté. */
    Mono<Void> noterSuspension(UUID inscriptionId, UUID institutionId, boolean suspendue, Instant depuis);

    record Etat(boolean retiree, boolean suspendue) {
    }
}
