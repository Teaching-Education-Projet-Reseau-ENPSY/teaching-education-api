package com.yowyob.teachingeducation.catalogue.adapter.out.plateforme;

import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Notifications par la façade du module plateforme (M9), seul point d'appel au core NOTIFICATION. */
@Component
class NotificationsPlateforme implements NotificationsPort {

    /** Titre et corps tronqués aux bornes de M9 (un titre de cours fait jusqu'à 200 caractères). */
    private static final int TITRE_MAX = 150;
    private static final int CORPS_MAX = 1800;

    private final NotifierUseCase notifier;

    NotificationsPlateforme(NotifierUseCase notifier) {
        this.notifier = notifier;
    }

    @Override
    public Mono<Void> notifier(String destinataireId, UUID institutionId, Sujet sujet, String titre, String corps) {
        ModeleNotification modele = switch (sujet) {
            case COURS_SOUMIS -> ModeleNotification.COURS_SOUMIS;
            case COURS_DECIDE -> ModeleNotification.COURS_DECIDE;
            case DOCUMENT_DELIVRE -> ModeleNotification.DOCUMENT_DELIVRE;
            case RECONNAISSANCE_DECIDEE -> ModeleNotification.RECONNAISSANCE_DECIDEE;
        };
        return notifier.envoyer(new EnvoyerNotificationCommande(destinataireId, institutionId, modele,
                couper(titre, TITRE_MAX), couper(corps, CORPS_MAX), Map.of())).then();
    }

    private static String couper(String texte, int max) {
        return texte.length() <= max ? texte : texte.substring(0, max - 1) + "…";
    }
}
