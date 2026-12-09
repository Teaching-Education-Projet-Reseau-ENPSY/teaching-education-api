package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface JournalRepositoryPort {

    Mono<ActionJournal> enregistrer(ActionJournal action);

    Flux<ActionJournal> page(PageDemandee page);

    Mono<Long> compter();
}
