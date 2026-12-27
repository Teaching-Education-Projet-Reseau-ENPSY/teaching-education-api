package com.yowyob.teachingeducation.comptes.application.port.out;

import reactor.core.publisher.Mono;

/** Notifications du module comptes, par la façade de M9. */
public interface NotificationsComptesPort {

    /** Modèle EXPORT_PRET : l'archive de l'utilisateur peut être téléchargée. */
    Mono<Void> exportPret(String utilisateurId);
}
