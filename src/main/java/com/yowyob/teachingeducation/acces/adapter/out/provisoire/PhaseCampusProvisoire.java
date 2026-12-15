package com.yowyob.teachingeducation.acces.adapter.out.provisoire;

import com.yowyob.teachingeducation.acces.application.port.out.PhaseCampusPort;
import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** PROVISOIRE, à remplacer avec M3 : phase inconnue, donc lecture campus refusée. */
@Component
class PhaseCampusProvisoire implements PhaseCampusPort {

    @Override
    public Mono<PhaseCampus> phaseDe(String institutionId) {
        return Mono.empty();
    }
}
