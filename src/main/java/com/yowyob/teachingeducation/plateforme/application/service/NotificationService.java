package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.PreferenceNotificationPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.PreferenceNotificationPort.Preference;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class NotificationService implements NotifierUseCase {

    private static final Logger JOURNAL = LoggerFactory.getLogger(NotificationService.class);

    private final ContexteRequete contexte;
    private final NotificationRepositoryPort notifications;
    private final EnvoiNotificationsPort envoi;
    private final PreferenceNotificationPort preferences;

    public NotificationService(ContexteRequete contexte, NotificationRepositoryPort notifications,
            EnvoiNotificationsPort envoi, PreferenceNotificationPort preferences) {
        this.contexte = contexte;
        this.notifications = notifications;
        this.envoi = envoi;
        this.preferences = preferences;
    }

    @Override
    public Mono<NotificationMetier> envoyer(EnvoyerNotificationCommande commande) {
        if (commande.destinataireId() == null || commande.destinataireId().isBlank()) {
            return Mono.error(new Erreurs.RequeteInvalide("DESTINATAIRE_OBLIGATOIRE",
                    "Le destinataire de la notification est obligatoire."));
        }
        NotificationMetier locale;
        try {
            locale = NotificationMetier.nouvelle(commande.destinataireId(), commande.institutionId(),
                    commande.modele(), commande.titre(), commande.corps());
        } catch (IllegalArgumentException e) {
            return Mono.error(new Erreurs.RequeteInvalide("NOTIFICATION_INVALIDE", e.getMessage()));
        }
        return notifications.enregistrer(locale).flatMap(this::tenterEnvoi);
    }

    Mono<NotificationMetier> tenterEnvoi(NotificationMetier n) {
        return preferences.emailActif(n.destinataireId(), n.modele())
                .defaultIfEmpty(true)
                .flatMap(email -> envoi.livrer(n.destinataireId(), n.modele(), n.titre(), n.corps(), null, email))
                .flatMap(id -> notifications.enregistrer(n.envoyee(id)))
                .onErrorResume(e -> {
                    JOURNAL.warn("Échec d'envoi de notification {} : {}", n.id(), e.toString());
                    return notifications.enregistrer(n.echec(e.getMessage()));
                });
    }

    @Override
    public Mono<NotificationMetier> envoyerParAdministration(EnvoyerNotificationCommande commande) {
        return contexte.administrateurPlateforme().then(envoyer(commande));
    }

    @Override
    public Mono<PageReponse<NotificationMetier>> boite(PageDemandee page) {
        return contexte.utilisateur()
                .flatMap(moi -> PageReponse.de(notifications.page(moi.id(), page), notifications.compter(moi.id()),
                        page));
    }

    @Override
    public Mono<NotificationMetier> marquerLue(UUID notificationId) {
        return contexte.utilisateur().flatMap(moi -> notifications.trouver(notificationId, moi.id())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Notification introuvable.")))
                .flatMap(n -> notifications.enregistrer(n.marquerLue())));
    }

    @Override
    public Mono<TicketTempsReel> ticketTempsReel() {
        return contexte.institution().flatMap(ctx -> contexte.appelKernel()
                .flatMap(appel -> envoi.ticketTempsReel(appel, ctx.institutionId())));
    }

    @Override
    public Mono<Long> relancerEnAttente() {
        return notifications.aRelancer(Instant.now())
                .concatMap(this::tenterEnvoi)
                .count();
    }

    @Override
    public Flux<Preference> preferences() {
        return contexte.utilisateur().flatMapMany(moi -> preferences.lister(moi.id()));
    }

    @Override
    public Mono<Void> enregistrerPreference(ModeleNotification modele, boolean emailActif) {
        return contexte.utilisateur().flatMap(moi -> preferences.enregistrer(moi.id(), modele, emailActif));
    }
}
