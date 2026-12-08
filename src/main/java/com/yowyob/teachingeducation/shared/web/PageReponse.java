package com.yowyob.teachingeducation.shared.web;

import java.util.List;
import java.util.function.Function;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Page de résultats renvoyée par toutes les listes de l'API.
 *
 * @param elements éléments de la page
 * @param page     numéro de la page (à partir de 0)
 * @param taille   taille demandée
 * @param total    nombre total d'éléments
 * @param pages    nombre total de pages
 */
public record PageReponse<T>(List<T> elements, int page, int taille, long total, int pages) {

    public static <T> Mono<PageReponse<T>> de(Flux<T> elements, Mono<Long> total, PageDemandee demande) {
        return Mono.zip(elements.collectList(), total)
                .map(t -> new PageReponse<>(t.getT1(), demande.page(), demande.taille(), t.getT2(),
                        (int) ((t.getT2() + demande.taille() - 1) / demande.taille())));
    }

    public <R> PageReponse<R> map(Function<T, R> conversion) {
        return new PageReponse<>(elements.stream().map(conversion).toList(), page, taille, total, pages);
    }
}
