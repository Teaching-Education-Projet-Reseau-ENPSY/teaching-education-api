package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.application.port.out.PreferenceNotificationPort.Preference;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface NotifierUseCase {

    Mono<NotificationMetier> envoyer(EnvoyerNotificationCommande commande);

    Mono<NotificationMetier> envoyerParAdministration(EnvoyerNotificationCommande commande);

    Mono<PageReponse<NotificationMetier>> boite(PageDemandee page);

    Mono<NotificationMetier> marquerLue(UUID notificationId);

    Mono<TicketTempsReel> ticketTempsReel();

    Mono<Long> relancerEnAttente();

    Flux<Preference> preferences();

    Mono<Void> enregistrerPreference(ModeleNotification modele, boolean emailActif);

    record EnvoyerNotificationCommande(String destinataireId, UUID institutionId, ModeleNotification modele,
            String titre, String corps, Map<String, String> variables) {
    }
}
