package com.yowyob.teachingeducation.campus.adapter.out.notification;

import com.yowyob.teachingeducation.campus.application.port.out.NotificationClassePort;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class NotificationClassePlateformeAdapter implements NotificationClassePort {

    private final NotifierUseCase notifier;

    NotificationClassePlateformeAdapter(NotifierUseCase notifier) {
        this.notifier = notifier;
    }

    @Override
    public Mono<Void> notifierPublicationRessource(
            UUID institutionId, UUID classeId, RessourceClasse ressource, List<String> destinatairesIds) {
        String titre = "Nouvelle ressource publiée : " + ressource.titre();
        String corps = "La ressource « " + ressource.titre() + " » est désormais disponible dans votre classe.";
        Map<String, String> variables = Map.of(
                "classeId", classeId.toString(),
                "ressourceId", ressource.id().toString(),
                "titre", ressource.titre());

        return Flux.fromIterable(destinatairesIds)
                .concatMap(destinataireId -> notifier.envoyer(new EnvoyerNotificationCommande(
                        destinataireId,
                        institutionId,
                        ModeleNotification.RESSOURCE_DISPONIBLE,
                        titre,
                        corps,
                        variables)))
                .then();
    }
}