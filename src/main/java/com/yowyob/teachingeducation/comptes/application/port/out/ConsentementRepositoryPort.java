package com.yowyob.teachingeducation.comptes.application.port.out;

import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Consentements des comptes publics. Chaque méthode filtre sur l'utilisateur : il n'existe pas de
 * lecture d'un consentement par son seul identifiant. Pas de modification ni de suppression :
 * l'historique est en ajout seul.
 */
public interface ConsentementRepositoryPort {

    Mono<Consentement> trouver(String utilisateurId, DocumentConsentement document, String version);

    /** Le plus récent pour ce document, quelle que soit la version. */
    Mono<Consentement> dernier(String utilisateurId, DocumentConsentement document);

    /**
     * Insère le consentement. Renvoie faux, sans erreur, si un consentement existe déjà pour le même
     * utilisateur, document et version (requête simultanée arrivée la première).
     */
    Mono<Boolean> inserer(Consentement consentement);

    Flux<Consentement> page(String utilisateurId, PageDemandee page);

    Mono<Long> compter(String utilisateurId);
}
