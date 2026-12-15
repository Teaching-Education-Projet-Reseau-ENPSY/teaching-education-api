package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.CleParametre;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ParametreRepositoryPort {

    Mono<ParametrePlateforme> enregistrer(ParametrePlateforme parametre);

    Mono<ParametrePlateforme> enVigueur(CleParametre cle, Instant a);

    Flux<ParametrePlateforme> page(PageDemandee page);

    Mono<Long> compter();
}
