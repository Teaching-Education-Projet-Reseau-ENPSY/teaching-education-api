package com.yowyob.teachingeducation.shared.securite;

import reactor.core.publisher.Mono;

/**
 * Lecture des suspensions actives, utilisée par le filtre de sécurité à chaque requête authentifiée.
 * Implémenté par le module plateforme (cache court).
 */
public interface ConsultationSuspensionsPort {

    Mono<Boolean> estActivementSuspendu(String utilisateurId);

    void invalider(String utilisateurId);
}
