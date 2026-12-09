package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class NotificationService implements NotifierUseCase {

    private final ContexteRequete contexte;
    private final NotificationRepositoryPort notifications;
    private final EnvoiNotificationsPort envoi;

    public NotificationService(ContexteRequete contexte, NotificationRepositoryPort notifications,
            EnvoiNotificationsPort envoi) {
        this.contexte = contexte;
        this.notifications = notifications;
        this.envoi = envoi;
    }

    @Override
    public Mono<NotificationMetier> envoyer(EnvoyerNotificationCommande commande) {
        if (commande.destinataireId() == null || commande.destinataireId().isBlank()) {
            return Mono.error(new Erreurs.RequeteInvalide("DESTINATAIRE_OBLIGATOIRE",
                    "Le destinataire de la notification est obligatoire."));
        }
        return envoi.livrer(commande.destinataireId(), commande.modele(), commande.titre(), commande.corps(),
                        commande.variables())
                .onErrorReturn("")
                .flatMap(kernelId -> {
                    try {
                        return notifications.enregistrer(NotificationMetier.nouvelle(commande.destinataireId(),
                                commande.institutionId(), commande.modele(), commande.titre(), commande.corps(),
                                kernelId.isBlank() ? null : kernelId));
                    } catch (IllegalArgumentException e) {
                        return Mono.error(new Erreurs.RequeteInvalide("NOTIFICATION_INVALIDE", e.getMessage()));
                    }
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
    public Mono<String> ticketTempsReel() {
        return contexte.appelKernel().flatMap(envoi::ticketTempsReel);
    }
}
