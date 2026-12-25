package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDecidee;
import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDemandee;
import reactor.core.publisher.Mono;

/**
 * Suites d'une soumission ou d'une décision, HORS requête (appelé par l'abonné aux événements de
 * revue) : aucun contexte d'utilisateur, aucun contrôle de droits.
 */
public interface SuivreRevuesUseCase {

    /** Cours de campus : chaque administrateur de l'institution est prévenu (CU36). */
    Mono<Void> revueDemandee(RevueDemandee revue);

    /** L'auteur est prévenu de la décision, avec le motif s'il y en a un (CU39). */
    Mono<Void> revueDecidee(RevueDecidee decision);
}
