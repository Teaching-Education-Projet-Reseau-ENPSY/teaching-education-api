package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import reactor.core.publisher.Mono;

/** Boîte d'envoi en mémoire : comme la vraie, une clé déjà vue n'ajoute rien (renvoie false). */
final class FauxEvenements implements PublicationEvenements {

    private final List<EvenementAPublier> publies = new ArrayList<>();
    private final Set<String> cles = new HashSet<>();

    @Override
    public Mono<Boolean> publier(EvenementAPublier evenement) {
        boolean nouveau = cles.add(evenement.type() + "|" + evenement.cleIdempotence());
        if (nouveau) {
            publies.add(evenement);
        }
        return Mono.just(nouveau);
    }

    List<EvenementAPublier> tous() {
        return List.copyOf(publies);
    }

    List<EvenementAPublier> de(String type) {
        return publies.stream().filter(e -> e.type().equals(type)).toList();
    }

    /** Événements destinés aux autres modules ({@code catalogue.cours.*}), sans ceux de la revue. */
    List<EvenementAPublier> duCatalogue() {
        return publies.stream().filter(e -> e.type().startsWith("catalogue.cours.")).toList();
    }
}
