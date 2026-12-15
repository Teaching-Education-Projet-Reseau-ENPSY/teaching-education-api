package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface SuspensionRepositoryPort {

    Mono<Suspension> enregistrer(Suspension suspension);

    Mono<Suspension> trouver(UUID id);

    Mono<Suspension> activeDe(String utilisateurId);

    Flux<Suspension> page(boolean activesSeulement, PageDemandee page);

    Mono<Long> compter(boolean activesSeulement);
}
