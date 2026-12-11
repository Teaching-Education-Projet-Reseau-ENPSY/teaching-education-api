package com.yowyob.teachingeducation.acces.application.port.out;

import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Cours d'une version de programme. À fournir avec M4 : l'événement d'inscription ne les liste pas. */
public interface CoursDuProgrammePort {

    Mono<List<String>> coursDe(UUID institutionId, UUID programmeVersionId);
}
