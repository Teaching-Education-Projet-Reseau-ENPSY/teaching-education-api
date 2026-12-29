package com.yowyob.teachingeducation.campus.application.port.out;

import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProgrammeCoursRepositoryPort {

    Mono<ProgrammeCours> enregistrer(ProgrammeCours lien);

    Flux<ProgrammeCours> listerParProgramme(UUID programmeId, UUID institutionId);

    Mono<Void> supprimer(UUID programmeId, UUID coursId, UUID institutionId);
}