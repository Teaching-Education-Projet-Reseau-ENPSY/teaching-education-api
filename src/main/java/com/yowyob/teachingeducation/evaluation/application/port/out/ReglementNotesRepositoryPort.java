package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persistance des règlements de notes, strictement filtrée par institution. */
public interface ReglementNotesRepositoryPort {

    Mono<ReglementNotes> enregistrer(ReglementNotes reglement);

    Mono<ReglementNotes> trouver(UUID reglementId, UUID institutionId);

    Mono<ReglementNotes> trouverDernier(UUID programmeVersionId, UUID institutionId);

    Flux<ReglementNotes> listerParProgramme(UUID programmeVersionId, UUID institutionId, PageDemandee page);

    Mono<Long> compterParProgramme(UUID programmeVersionId, UUID institutionId);
}
