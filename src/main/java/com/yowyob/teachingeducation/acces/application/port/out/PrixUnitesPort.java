package com.yowyob.teachingeducation.acces.application.port.out;

import java.util.Collection;
import java.util.Map;
import reactor.core.publisher.Mono;

/** À implémenter avec le module vente (M7) : prix de base des unités (poids de la progression). */
public interface PrixUnitesPort {

    /** Prix en XAF par identifiant d'unité ; une unité absente de la réponse est gratuite. */
    Mono<Map<String, Long>> prixDe(Collection<String> uniteIds);
}
