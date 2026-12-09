package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ParametreRepositoryPort {

    Mono<ParametrePlateforme> enregistrer(ParametrePlateforme parametre);

    Flux<ParametrePlateforme> page(PageDemandee page);

    Mono<Long> compter();
}
