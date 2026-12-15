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

    Flux<AccesSupport> pageDemandeur(String demandeurId, PageDemandee page);

    Mono<Long> compterDemandeur(String demandeurId);

    Mono<AccesSupport> actif(UUID institutionId, Instant maintenant);

    Flux<AccesSupport> expires(Instant maintenant);
}
