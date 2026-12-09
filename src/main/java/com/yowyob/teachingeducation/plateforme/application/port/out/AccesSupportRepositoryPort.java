package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AccesSupportRepositoryPort {

    Mono<AccesSupport> enregistrer(AccesSupport acces);

    Mono<AccesSupport> trouver(UUID id);

    Flux<AccesSupport> pageInstitution(UUID institutionId, PageDemandee page);

    Mono<Long> compterInstitution(UUID institutionId);

    Flux<AccesSupport> expires(Instant maintenant);
}
