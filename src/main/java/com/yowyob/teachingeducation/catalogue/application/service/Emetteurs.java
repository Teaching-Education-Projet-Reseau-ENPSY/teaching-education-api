package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.out.CertificationRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.EtatInstitutionsPort;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * État courant d'un émetteur : le miroir des événements de M3 d'abord ; s'il ne connaît pas
 * l'institution (vérifiée avant le déploiement de M6, le relais ne rejoue pas les anciens
 * événements), l'état est lu chez M3.
 */
final class Emetteurs {

    private Emetteurs() {
    }

    static Mono<Emetteur> courant(CertificationRepositoryPort depot, EtatInstitutionsPort institutions,
            UUID institutionId) {
        return depot.emetteur(institutionId).flatMap(e -> e.etat() != EtatEmetteur.INCONNUE ? Mono.just(e)
                : institutions.etat(institutionId).filter(etat -> etat != EtatEmetteur.INCONNUE)
                        .map(etat -> new Emetteur(institutionId, etat, null))
                        .defaultIfEmpty(e));
    }
}
