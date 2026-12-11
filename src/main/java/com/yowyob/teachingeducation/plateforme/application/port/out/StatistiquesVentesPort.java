package com.yowyob.teachingeducation.plateforme.application.port.out;

import java.math.BigDecimal;
import java.time.Instant;
import reactor.core.publisher.Mono;

/** Fourni par M8. Implémentation simulée tant que le module n'est pas fusionné. */
public interface StatistiquesVentesPort {

    Mono<Long> nombreVentes(String vendeurId, Instant debut, Instant fin);

    Mono<BigDecimal> revenus(String vendeurId, Instant debut, Instant fin);
}
