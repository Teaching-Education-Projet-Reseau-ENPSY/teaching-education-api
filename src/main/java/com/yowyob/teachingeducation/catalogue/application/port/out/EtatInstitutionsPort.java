package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * État d'une institution lu chez M3, quand le miroir des événements ne la connaît pas encore (une
 * institution vérifiée avant le déploiement de M6 n'a envoyé aucun événement que M6 ait reçu).
 */
@FunctionalInterface
public interface EtatInstitutionsPort {

    /** Vide si M3 ne connaît pas l'institution. */
    Mono<EtatEmetteur> etat(UUID institutionId);
}
