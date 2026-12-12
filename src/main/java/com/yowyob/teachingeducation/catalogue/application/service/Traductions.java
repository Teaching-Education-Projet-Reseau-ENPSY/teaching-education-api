package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.domain.ElementIntrouvable;
import com.yowyob.teachingeducation.catalogue.domain.ViolationRegle;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import reactor.core.publisher.Mono;

/**
 * Traduit les erreurs du domaine en erreurs HTTP du format commun. Les violations d'unicité ne
 * sont PAS traitées ici : le socle les traduit en 409 (CONVENTIONS §6), avec le code déclaré dans
 * {@code CatalogueConfiguration}.
 */
final class Traductions {

    private Traductions() {
    }

    static <T> Mono<T> traduire(Mono<T> operation) {
        return operation
                .onErrorMap(ViolationRegle.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()))
                .onErrorMap(ElementIntrouvable.class, e -> new Erreurs.RessourceIntrouvable(e.getMessage()));
    }
}
