package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import java.math.BigDecimal;
import java.time.Instant;
import reactor.core.publisher.Mono;

/** Lecture pour M7 / M8 : valeur applicable aux opérations suivantes (effet_le ≤ instant). */
public interface LireParametresCommerciauxUseCase {

    Mono<BigDecimal> commissionPourcent(Instant a);

    Mono<Long> seuilVersementXaf(Instant a);

    Mono<ParametrePlateforme> commission(Instant a);

    Mono<ParametrePlateforme> seuilVersement(Instant a);
}
