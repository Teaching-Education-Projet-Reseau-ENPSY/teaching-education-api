package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort.FichierRefuse;
import com.yowyob.teachingeducation.catalogue.domain.ElementIntrouvable;
import com.yowyob.teachingeducation.catalogue.domain.ViolationRegle;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.core.publisher.Mono;

/**
 * Traduit les erreurs du domaine en erreurs HTTP du format commun.
 *
 * <ul>
 *   <li>Les violations d'unicité ne sont PAS traitées ici : le socle les traduit en 409
 *       (CONVENTIONS §6), avec le code déclaré dans {@code CatalogueConfiguration}. Toute autre
 *       erreur de base (contrainte CHECK, clé étrangère…) reste une erreur inattendue du socle.</li>
 *   <li>Une révision dépassée (verrou optimiste, {@code @Version}) devient 409
 *       {@code MODIFICATION_CONCURRENTE} : un autre utilisateur vient de modifier le cours.</li>
 * </ul>
 */
final class Traductions {

    private Traductions() {
    }

    static <T> Mono<T> traduire(Mono<T> operation) {
        return operation
                .onErrorMap(ViolationRegle.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()))
                .onErrorMap(ElementIntrouvable.class, e -> new Erreurs.RessourceIntrouvable(e.getMessage()))
                .onErrorMap(FichierRefuse.class, e -> new Erreurs.RegleMetier("FICHIER_REFUSE", e.getMessage()))
                .onErrorMap(OptimisticLockingFailureException.class, e -> new Erreurs.Conflit(
                        "MODIFICATION_CONCURRENTE",
                        "Le cours vient d'être modifié par une autre requête : rechargez-le et recommencez."));
    }
}
