package com.yowyob.teachingeducation.acces.application.port.out;

import com.yowyob.teachingeducation.acces.domain.UniteRef;
import reactor.core.publisher.Mono;

/** À implémenter avec le module catalogue (M6) : renvoie vide si l'unité n'existe pas. */
public interface CatalogueUnitesPort {
    Mono<UniteRef> trouverUnite(String uniteId);
}
