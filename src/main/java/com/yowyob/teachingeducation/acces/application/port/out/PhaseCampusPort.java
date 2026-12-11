package com.yowyob.teachingeducation.acces.application.port.out;

import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import reactor.core.publisher.Mono;

/** À implémenter avec le module institutions (M3), qui calcule les phases de fin d'abonnement. */
public interface PhaseCampusPort {
    Mono<PhaseCampus> phaseDe(String institutionId);
}
