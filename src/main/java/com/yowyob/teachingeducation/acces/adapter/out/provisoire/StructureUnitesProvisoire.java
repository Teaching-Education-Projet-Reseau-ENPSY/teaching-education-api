package com.yowyob.teachingeducation.acces.adapter.out.provisoire;

import com.yowyob.teachingeducation.acces.application.port.out.StructureUnitesPort;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** PROVISOIRE, à remplacer avec M6 : aucune unité n'est connue, donc aucune progression n'est possible. */
@Component
class StructureUnitesProvisoire implements StructureUnitesPort {

    @Override
    public Mono<StructureUnite> unite(String uniteId) {
        return Mono.empty();
    }

    @Override
    public Flux<StructureUnite> unitesDuCours(String coursId) {
        return Flux.empty();
    }
}
