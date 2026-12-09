package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.plateforme.application.port.out.StatistiquesInstitutionPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.StatistiquesVentesPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class StatistiquesSimulees implements StatistiquesInstitutionPort, StatistiquesVentesPort {

    @Override
    public Mono<Long> inscrits(UUID institutionId, Instant debut, Instant fin) {
        return Mono.just(0L);
    }

    @Override
    public Mono<Long> comptesActives(UUID institutionId, Instant debut, Instant fin) {
        return Mono.just(0L);
    }

    @Override
    public Mono<Long> etudiantsActifs(UUID institutionId, Instant debut, Instant fin) {
        return Mono.just(0L);
    }

    @Override
    public Mono<Long> nombreVentes(String vendeurId, Instant debut, Instant fin) {
        return Mono.just(0L);
    }

    @Override
    public Mono<BigDecimal> revenus(String vendeurId, Instant debut, Instant fin) {
        return Mono.just(BigDecimal.ZERO);
    }
}
