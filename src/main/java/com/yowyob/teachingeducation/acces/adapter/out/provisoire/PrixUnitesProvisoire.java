package com.yowyob.teachingeducation.acces.adapter.out.provisoire;

import com.yowyob.teachingeducation.acces.application.port.out.PrixUnitesPort;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * PROVISOIRE, à remplacer avec M7. Échoue volontairement : sans les prix, la progression d'un achat
 * serait fausse (elle est pondérée par les prix), mieux vaut ne rien afficher.
 */
@Component
class PrixUnitesProvisoire implements PrixUnitesPort {

    @Override
    public Mono<Map<String, Long>> prixDe(Collection<String> uniteIds) {
        return Mono.error(new IllegalStateException("Prix des unités pas encore fournis (M7)."));
    }
}
