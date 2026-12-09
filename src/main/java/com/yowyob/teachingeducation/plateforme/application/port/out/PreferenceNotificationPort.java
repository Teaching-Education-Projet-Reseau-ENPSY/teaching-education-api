package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PreferenceNotificationPort {

    Mono<Boolean> emailActif(String utilisateurId, ModeleNotification modele);

    Mono<Void> enregistrer(String utilisateurId, ModeleNotification modele, boolean emailActif);

    Flux<Preference> lister(String utilisateurId);

    record Preference(ModeleNotification modele, boolean emailActif) {
    }
}
