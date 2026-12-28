package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Décision de lecture de M8 (acces) pour l'utilisateur de la requête en cours. */
public interface DroitsLecturePort {

    /**
     * Vide si la lecture est autorisée ; sinon le motif de refus de M8 (AUCUN_DROIT_ACTIF,
     * COMPTE_NON_ACTIF…). 404 si M8 ne connaît pas l'unité ou si elle est d'une autre institution.
     */
    Mono<String> refus(UUID uniteId);
}
