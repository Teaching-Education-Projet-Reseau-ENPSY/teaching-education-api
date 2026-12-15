package com.yowyob.teachingeducation.acces.adapter.out.provisoire;

import com.yowyob.teachingeducation.acces.application.port.out.CatalogueUnitesPort;
import com.yowyob.teachingeducation.acces.domain.UniteRef;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** PROVISOIRE, à remplacer avec M6 : aucune unité n'est connue, donc rien n'est lisible. */
@Component
class CatalogueUnitesProvisoire implements CatalogueUnitesPort {

    @Override
    public Mono<UniteRef> trouverUnite(String uniteId) {
        return Mono.empty();
    }
}
