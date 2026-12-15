package com.yowyob.teachingeducation.acces.application.port.in;

import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import reactor.core.publisher.Mono;

/** Gel et réouverture des droits. Chaque méthode renvoie le nombre de droits modifiés. */
public interface SuspendreDroitUseCase {

    Mono<Long> suspendreParReference(OrigineDroit origine, String referenceOrigine);

    Mono<Long> reactiverParReference(OrigineDroit origine, String referenceOrigine);
}
