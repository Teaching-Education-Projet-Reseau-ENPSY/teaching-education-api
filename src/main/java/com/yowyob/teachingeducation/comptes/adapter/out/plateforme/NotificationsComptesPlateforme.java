package com.yowyob.teachingeducation.comptes.adapter.out.plateforme;

import com.yowyob.teachingeducation.comptes.application.port.out.NotificationsComptesPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Notifications par la façade du module plateforme (M9), seul point d'appel au core NOTIFICATION. */
@Component
class NotificationsComptesPlateforme implements NotificationsComptesPort {

    private final NotifierUseCase notifier;

    NotificationsComptesPlateforme(NotifierUseCase notifier) {
        this.notifier = notifier;
    }

    /** Compte public : aucune institution. */
    @Override
    public Mono<Void> exportPret(String utilisateurId) {
        return notifier.envoyer(new EnvoyerNotificationCommande(utilisateurId, null, ModeleNotification.EXPORT_PRET,
                "Vos données sont prêtes",
                "L'archive de vos données personnelles est prête. Téléchargez-la depuis votre compte, "
                        + "rubrique « Mes données », avant sa date d'expiration.",
                Map.of())).then();
    }
}
