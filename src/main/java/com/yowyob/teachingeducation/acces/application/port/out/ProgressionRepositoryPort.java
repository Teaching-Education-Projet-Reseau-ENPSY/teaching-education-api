package com.yowyob.teachingeducation.acces.application.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import reactor.core.publisher.Mono;

public interface ProgressionRepositoryPort {

    /** Ajoute des éléments à l'ensemble des éléments consommés. Un doublon est ignoré sans erreur. */
    Mono<Void> noterElements(String utilisateurId, String uniteId, Collection<Integer> elements, Instant vuLe);

    /** Journalise l'accord de téléchargement. Rejouer ne change rien. */
    Mono<Void> noterTelechargement(String utilisateurId, String uniteId, Instant accordLe);

    Mono<Etat> lire(String utilisateurId, String uniteId);

    record Etat(Set<Integer> elementsConsommes, boolean telechargee) {
    }
}
