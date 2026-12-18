package com.yowyob.teachingeducation.campus.adapter.out.notification;

import com.yowyob.teachingeducation.campus.application.port.out.NotificationClassePort;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class NotificationClassePlateformeAdapter implements NotificationClassePort {

    private static final Logger log = LoggerFactory.getLogger(NotificationClassePlateformeAdapter.class);
    private static final String TITRE_FIXE = "Nouvelle ressource disponible";

    private final NotifierUseCase notifier;

    NotificationClassePlateformeAdapter(NotifierUseCase notifier) {
        this.notifier = notifier;
    }

    @Override
    public Mono<Void> notifierPublicationRessource(
            UUID institutionId, UUID classeId, RessourceClasse ressource, List<String> destinatairesIds) {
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
                                TITRE_FIXE,
                                corps,
                                variables))
                        .onErrorResume(e -> {
                            log.warn("Échec notification ressource {} pour {} : {}",
                                    ressource.id(), destinataireId, e.getMessage());
                            return Mono.empty();
                        }))
                .then();
    }
}