package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDecidee;
import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDemandee;
import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreRevuesUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort.Sujet;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Notifications de la revue. Appelé par l'abonné aux événements {@code catalogue.revue.*}, donc
 * après la validation de la transaction de la décision : une notification en échec ne l'annule pas,
 * et le relais du socle la retente.
 *
 * <p>Limite : le socle ne liste pas encore les administrateurs de la PLATEFORME ; pour un cours
 * public, la file de modération sert de signal (à compléter avec M1).
 */
@Service
public class RevuesService implements SuivreRevuesUseCase {

    private final NotificationsPort notifications;
    private final GererAutorisationsUseCase autorisations;

    public RevuesService(NotificationsPort notifications, GererAutorisationsUseCase autorisations) {
        this.notifications = notifications;
        this.autorisations = autorisations;
    }

    @Override
    public Mono<Void> revueDemandee(RevueDemandee revue) {
        String titre = "Cours à valider : " + revue.titre();
        String corps = "La version " + revue.version() + " du cours « " + revue.titre()
                + " » attend votre validation.";
        // cours public : les administrateurs de la plateforme le modèrent (CU39) ; campus : ceux de l'institution
        Flux<String> moderateurs = revue.institutionId() == null
                ? autorisations.utilisateursPlateforme(RolePlateforme.ADMINISTRATEUR)
                : autorisations.utilisateursAyant(revue.institutionId(), RoleCampus.ADMINISTRATEUR);
        return moderateurs
                .filter(admin -> !admin.equals(revue.auteurId()))
                .concatMap(admin -> notifications.notifier(admin, revue.institutionId(), Sujet.COURS_SOUMIS, titre,
                        corps))
                .then();
    }

    @Override
    public Mono<Void> revueDecidee(RevueDecidee d) {
        String issue = switch (d.decision()) {
            case "PUBLIEE" -> "a été publiée";
            case "REFUSEE" -> "a été refusée";
            case "RETIREE" -> "a été retirée";
            default -> "a changé d'état";
        };
        String corps = "La version " + d.version() + " de votre cours « " + d.titre() + " » " + issue + "."
                + (d.motif() == null ? "" : " Motif : " + d.motif());
        return notifications.notifier(d.auteurId(), d.institutionId(), Sujet.COURS_DECIDE,
                "Décision sur votre cours : " + d.titre(), corps);
    }
}
