package com.yowyob.teachingeducation.comptes.adapter.out.acces;

import com.yowyob.teachingeducation.comptes.application.port.out.VersementsEnCoursPort;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * PROVISOIRE : M8 n'offre pas encore de port d'entrée sur les versements (registre et versements,
 * étape 5). Aucun versement ne peut donc être en cours : la suppression est effectuée tout de suite.
 * À remplacer par un appel au port d'entrée de M8 dès qu'il existe (contrat comptes.yaml).
 */
@Component
class VersementsEnCoursProvisoire implements VersementsEnCoursPort {

    @Override
    public Mono<Boolean> enCours(String vendeurId) {
        return Mono.just(false);
    }
}
