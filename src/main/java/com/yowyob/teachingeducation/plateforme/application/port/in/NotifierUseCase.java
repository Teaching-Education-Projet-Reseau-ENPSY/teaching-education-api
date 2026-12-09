package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Façade notifications : seul point d'appel au core NOTIFICATION.
 * {@link #envoyer} est utilisable hors requête HTTP (webhook, tâche).
 */
public interface NotifierUseCase {

    /** Appel inter-module (webhook, tâche, autre service). Pas de contrôle de rôle ici. */
    Mono<NotificationMetier> envoyer(EnvoyerNotificationCommande commande);

    /** Envoi depuis l'API REST : réservé à l'administrateur de la plateforme. */
    Mono<NotificationMetier> envoyerParAdministration(EnvoyerNotificationCommande commande);

    Mono<PageReponse<NotificationMetier>> boite(PageDemandee page);

    Mono<NotificationMetier> marquerLue(UUID notificationId);

    Mono<String> ticketTempsReel();

    record EnvoyerNotificationCommande(String destinataireId, UUID institutionId, ModeleNotification modele,
            String titre, String corps, Map<String, String> variables) {
    }
}
