package com.yowyob.teachingeducation.comptes.application.port.out;

import reactor.core.publisher.Mono;

/**
 * Besoin envers M8 (CU02, 3a1) : un vendeur a-t-il un versement en cours ? Si oui, sa suppression
 * est différée jusqu'à la clôture du versement.
 */
public interface VersementsEnCoursPort {

    Mono<Boolean> enCours(String vendeurId);
}
