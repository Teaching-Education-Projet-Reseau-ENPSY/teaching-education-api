package com.yowyob.teachingeducation.comptes.application.port.in;

import reactor.core.publisher.Mono;

/** Tâches de fond des exports (TachesComptes) et purge à la suppression du compte. */
public interface TraiterExportsUseCase {

    /**
     * Supprime les archives arrivées à échéance (l'export passe à EXPIRE) et met en échec les
     * préparations interrompues (redémarrage de l'API pendant la production).
     *
     * @return nombre d'exports expirés ou mis en échec
     */
    Mono<Long> nettoyer();

    /** Supprime toutes les archives d'un utilisateur ; ses exports passent à EXPIRE. */
    Mono<Long> purger(String utilisateurId);
}
