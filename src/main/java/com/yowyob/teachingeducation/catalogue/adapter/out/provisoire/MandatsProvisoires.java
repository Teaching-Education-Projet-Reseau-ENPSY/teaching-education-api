package com.yowyob.teachingeducation.catalogue.adapter.out.provisoire;

import com.yowyob.teachingeducation.catalogue.application.port.out.MandatsCertificationPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * PROVISOIRE, à remplacer avec les partenariats de M8 (RF-PAR-02) : aucun mandat, donc une
 * institution ne certifie que ses propres cours de campus.
 */
@Component
class MandatsProvisoires implements MandatsCertificationPort {

    @Override
    public Mono<Boolean> aMandat(UUID institutionId, UUID coursId, Instant date) {
        return Mono.just(false);
    }
}
