package com.yowyob.teachingeducation.acces.application.port.in;

import reactor.core.publisher.Mono;

/**
 * Qui peut lire le chiffre d'affaires d'un vendeur ? Un vendeur est une organisation Yowyob : celle d'une
 * institution, ou l'organisation personnelle d'un formateur indépendant.
 */
public interface AutoriserReleveVendeurUseCase {

    /**
     * Passe si l'utilisateur est administrateur de la plateforme, ou formateur lisant sa propre organisation
     * personnelle, ou administrateur de l'institution propriétaire de l'organisation demandée. Sinon 403 : être
     * simplement membre de l'institution (ou connecté dans son organisation) ne suffit pas.
     */
    Mono<Void> exiger(String utilisateurId, String organisationSession, boolean administrateurPlateforme,
            String vendeurId);
}
