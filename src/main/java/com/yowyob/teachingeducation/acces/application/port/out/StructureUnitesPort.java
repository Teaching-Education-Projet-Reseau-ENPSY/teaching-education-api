package com.yowyob.teachingeducation.acces.application.port.out;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** À implémenter avec le module catalogue (M6) : découpage des unités, mesuré par la progression. */
public interface StructureUnitesPort {

    /** Vide si l'unité n'existe pas. */
    Mono<StructureUnite> unite(String uniteId);

    Flux<StructureUnite> unitesDuCours(String coursId);

    /**
     * @param nombreElements pages, minutes ou questions ; 1 pour un lien ou un fichier
     * @param obligatoire    compte dans la progression du cours
     */
    record StructureUnite(String uniteId, String coursId, int nombreElements, boolean obligatoire,
            boolean telechargeable) {
    }
}
