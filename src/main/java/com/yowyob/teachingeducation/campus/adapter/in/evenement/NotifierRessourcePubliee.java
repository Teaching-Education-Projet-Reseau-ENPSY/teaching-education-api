package com.yowyob.teachingeducation.campus.adapter.in.evenement;

import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.NotificationClassePort;
import com.yowyob.teachingeducation.campus.application.port.out.RessourceClasseRepositoryPort;
import com.yowyob.teachingeducation.campus.application.service.RessourcePublieeCharge;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Notifie les étudiants actifs d'une classe virtuelle lorsqu'une ressource est publiée.
 */
@Component
class NotifierRessourcePubliee implements AbonneEvenement {

    public static final String TYPE_EVENEMENT = "campus.ressource.publiee";

    private final ClasseVirtuelleRepositoryPort classes;
    private final RessourceClasseRepositoryPort ressources;
    private final InscriptionRepositoryPort inscriptions;
    private final NotificationClassePort notifications;

    NotifierRessourcePubliee(
            ClasseVirtuelleRepositoryPort classes,
            RessourceClasseRepositoryPort ressources,
            InscriptionRepositoryPort inscriptions,
            NotificationClassePort notifications) {
        this.classes = classes;
        this.ressources = ressources;
        this.inscriptions = inscriptions;
        this.notifications = notifications;
    }

    @Override
    public String nom() {
        return "campus.notifications-ressource";
    }

    @Override
    public Set<String> types() {
        return Set.of(TYPE_EVENEMENT);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        RessourcePublieeCharge charge = evenement.charge(RessourcePublieeCharge.class);
        return classes.trouver(charge.classeId(), charge.institutionId())
                .flatMap(classe -> ressources.trouver(charge.ressourceId(), charge.classeId(), charge.institutionId())
                        .flatMap(ressource -> classes.listerMembres(classe.id(), charge.institutionId())
                                .filter(membre -> membre.role() == RoleClasse.ETUDIANT)
                                .map(ClasseMembre::utilisateurId)
                                .distinct()
                                .filterWhen(etudiantId -> classe.programmeId() == null
                                        ? Mono.just(true)
                                        : inscriptions.existeInscriptionActive(charge.institutionId(), etudiantId, classe.programmeId()))
                                .collectList()
                                .flatMap(destinataires -> destinataires.isEmpty()
                                        ? Mono.empty()
                                        : notifications.notifierPublicationRessource(
                                                charge.institutionId(), classe.id(), ressource, destinataires))));
    }
}