package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererRessourcesClasseUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.NotificationClassePort;
import com.yowyob.teachingeducation.campus.application.port.out.RessourceClasseRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.EtatRessource;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class RessourceClasseService implements GererRessourcesClasseUseCase {

    private final ContexteRequete contexte;
    private final ClasseVirtuelleRepositoryPort classes;
    private final RessourceClasseRepositoryPort ressources;
    private final NotificationClassePort notifications;

    public RessourceClasseService(
            ContexteRequete contexte,
            ClasseVirtuelleRepositoryPort classes,
            RessourceClasseRepositoryPort ressources,
            NotificationClassePort notifications) {
        this.contexte = contexte;
        this.classes = classes;
        this.ressources = ressources;
        this.notifications = notifications;
    }

    @Override
    public Mono<RessourceClasse> ajouterRessource(UUID classeId, CreerRessourceCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> verifierDroitEditionClasse(ctx, c.id())
                                .thenReturn(RessourceClasse.nouvelle(
                                        ctx.institutionId(),
                                        c.id(),
                                        commande.titre(),
                                        commande.type(),
                                        commande.echeance(),
                                        commande.fichierId())))
                        .flatMap(ressources::enregistrer));
    }

    @Override
    public Mono<PageReponse<RessourceClasse>> listerRessources(UUID classeId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> verifierDroitLectureRessources(ctx, c.id())
                                .then(Mono.defer(() -> {
                                    if (ctx.aUnDe(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)) {
                                        return PageReponse.de(
                                                ressources.page(c.id(), ctx.institutionId(), page),
                                                ressources.compter(c.id(), ctx.institutionId()),
                                                page);
                                    }
                                    // CU18 : un étudiant membre ne voit que les ressources publiées
                                    return PageReponse.de(
                                            ressources.pageParEtat(c.id(), ctx.institutionId(), EtatRessource.PUBLIEE, page),
                                            ressources.compterParEtat(c.id(), ctx.institutionId(), EtatRessource.PUBLIEE),
                                            page);
                                }))));
    }

    @Override
    public Mono<RessourceClasse> publierRessource(UUID classeId, UUID ressourceId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> verifierDroitEditionClasse(ctx, classeId)
                        .then(ressources.trouver(ressourceId, classeId, ctx.institutionId()))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Ressource introuvable.")))
                        .flatMap(r -> ressources.mettreAJour(r.publier()))
                        .flatMap(publiee -> notifierMembresClasse(ctx.institutionId(), classeId, publiee)
                                .thenReturn(publiee)));
    }

    @Override
    public Mono<Void> supprimerRessource(UUID classeId, UUID ressourceId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> verifierDroitEditionClasse(ctx, classeId)
                        .then(ressources.trouver(ressourceId, classeId, ctx.institutionId()))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Ressource introuvable.")))
                        .flatMap(r -> ressources.supprimer(r.id(), classeId, ctx.institutionId())));
    }

    private Mono<Void> verifierDroitEditionClasse(ContexteInstitution ctx, UUID classeId) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.empty();
        }
        // CU16 : un formateur doit être affecté à cette classe dans campus_classe_membre
        return classes.existeMembre(ctx.institutionId(), classeId, ctx.utilisateurId(), RoleClasse.FORMATEUR)
                .flatMap(estFormateurClasse -> estFormateurClasse
                        ? Mono.empty()
                        : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas formateur affecté à cette classe.")));
    }

    private Mono<Void> verifierDroitLectureRessources(ContexteInstitution ctx, UUID classeId) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.empty();
        }
        if (ctx.a(RoleCampus.FORMATEUR)) {
            return classes.existeMembre(ctx.institutionId(), classeId, ctx.utilisateurId(), RoleClasse.FORMATEUR)
                    .flatMap(estFormateurClasse -> estFormateurClasse
                            ? Mono.empty()
                            : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas formateur affecté à cette classe.")));
        }
        // CU18 : un étudiant doit être membre de la classe
        return classes.estMembre(ctx.institutionId(), classeId, ctx.utilisateurId())
                .flatMap(estMembre -> estMembre
                        ? Mono.empty()
                        : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas membre de cette classe virtuelle.")));
    }

    private Mono<Void> notifierMembresClasse(UUID institutionId, UUID classeId, RessourceClasse ressource) {
        // CU16 inclut CU17 (« Notifier les membres »)
        return classes.listerMembres(classeId, institutionId)
                .filter(m -> m.role() == RoleClasse.ETUDIANT)
                .map(ClasseMembre::utilisateurId)
                .distinct()
                .collectList()
                .flatMap(destinataires -> destinataires.isEmpty()
                        ? Mono.empty()
                        : notifications.notifierPublicationRessource(institutionId, classeId, ressource, destinataires));
    }
}