package com.yowyob.teachingeducation.plateforme.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Fourni par M3/M4. Implémentation simulée tant que leurs modules ne sont pas fusionnés. */
public interface StatistiquesInstitutionPort {

    Mono<Long> inscrits(UUID institutionId, Instant debut, Instant fin);

    Mono<Long> comptesActives(UUID institutionId, Instant debut, Instant fin);

    Mono<Long> etudiantsActifs(UUID institutionId, Instant debut, Instant fin);
}
