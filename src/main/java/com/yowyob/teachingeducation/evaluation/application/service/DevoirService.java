package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererDevoirsUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.DevoirRepositoryPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.NotificationEvaluationPort;
import com.yowyob.teachingeducation.evaluation.domain.DepotDevoir;
import com.yowyob.teachingeducation.evaluation.domain.Devoir;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class DevoirService implements GererDevoirsUseCase {

    private final ContexteRequete contexte;
    private final DevoirRepositoryPort devoirs;
    private final NotificationEvaluationPort notifications;

    public DevoirService(ContexteRequete contexte, DevoirRepositoryPort devoirs,
            NotificationEvaluationPort notifications) {
        this.contexte = contexte;
        this.devoirs = devoirs;
        this.notifications = notifications;
    }

    @Override
    public Mono<Devoir> creer(CreerDevoirCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .map(ctx -> Devoir.nouveau(ctx.institutionId(), commande.matiereId(), commande.titre(),
                        commande.consignes(), commande.dateLimite(), commande.tailleMaxOctets(),
                        commande.typesAutorises(), ctx.utilisateurId()))
                .flatMap(devoirs::creerDevoir);
    }

    @Override
    @Transactional
    public Mono<Devoir> modifier(UUID devoirId, ModifierDevoirCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .flatMap(existant -> EvaluationErreurs.executer(() -> {
                            Instant maintenant = Instant.now();
                            Devoir modifie = existant.modifier(commande.titre(), commande.consignes(),
                                    commande.dateLimite(), commande.tailleMaxOctets(),
                                    commande.typesAutorises(), maintenant);
                            return new ModificationDevoir(existant, modifie, maintenant);
                        }))
                        .flatMap(mod -> {
                            Mono<Void> archivage = mod.existant().statut() == Devoir.StatutDevoir.PUBLIE
                                    ? devoirs.archiverVersionDevoir(
                                            Devoir.VersionDevoir.depuis(mod.existant(), ctx.utilisateurId(), mod.maintenant()))
                                    : Mono.empty();
                            return archivage.then(devoirs.mettreAJourDevoir(mod.modifie()));
                        }));
    }

    @Override
    public Mono<Devoir> publier(UUID devoirId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .flatMap(d -> EvaluationErreurs.executer(() -> d.publier(Instant.now())))
                        .flatMap(devoirs::mettreAJourDevoir)
                        .flatMap(publie -> notifications
                                .notifierDevoirPublie(ctx.institutionId(), publie.id(), publie.titre())
                                .thenReturn(publie)));
    }

    @Override
    public Mono<Devoir> fermer(UUID devoirId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .map(d -> d.fermer(Instant.now()))
                        .flatMap(devoirs::mettreAJourDevoir));
    }

    @Override
    public Mono<PageReponse<Devoir>> lister(UUID matiereId, PageDemandee page) {
        return contexte.institution().flatMap(ctx -> {
            boolean uniquementVisibles = !estFormateurOuAdmin(ctx);
            return PageReponse.de(
                    devoirs.listerDevoirs(ctx.institutionId(), matiereId, uniquementVisibles, page),
                    devoirs.compterDevoirs(ctx.institutionId(), matiereId, uniquementVisibles),
                    page);
        });
    }

    @Override
    public Mono<Devoir> consulter(UUID devoirId) {
        return contexte.institution()
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .flatMap(devoir -> {
                            if (!estFormateurOuAdmin(ctx) && !devoir.estVisibleAuxEtudiants()) {
                                return Mono.error(new Erreurs.RessourceIntrouvable("Devoir introuvable."));
                            }
                            return Mono.just(devoir);
                        }));
    }

    @Override
    @Transactional
    public Mono<DepotDevoir> deposer(UUID devoirId, DeposerDevoirCommande commande) {
        return contexte.institution(RoleCampus.ETUDIANT)
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .flatMap(devoir -> devoirs.compterTentativesEtudiant(
                                        devoirId, ctx.utilisateurId(), ctx.institutionId())
                                .flatMap(nb -> EvaluationErreurs.executer(() -> DepotDevoir.nouveau(
                                        devoir,
                                        ctx.utilisateurId(),
                                        nb + 1,
                                        commande.contenuTexte(),
                                        commande.fichierId(),
                                        commande.nomFichier(),
                                        commande.typeFichier(),
                                        commande.tailleOctets(),
                                        Instant.now())))
                                .flatMap(depot -> devoirs.marquerDepotsPrecedentsRemplaces(
                                                devoirId, ctx.utilisateurId(), ctx.institutionId())
                                        .then(devoirs.creerDepot(depot)))));
    }

    @Override
    public Mono<PageReponse<DepotDevoir>> listerDepots(UUID devoirId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .flatMap(ignored -> {
                            String filtreEtudiant = estFormateurOuAdmin(ctx) ? null : ctx.utilisateurId();
                            return PageReponse.de(
                                    devoirs.listerDepots(devoirId, ctx.institutionId(), filtreEtudiant, page),
                                    devoirs.compterDepots(devoirId, ctx.institutionId(), filtreEtudiant),
                                    page);
                        }));
    }

    @Override
    public Mono<DepotDevoir> corrigerDepot(UUID devoirId, UUID depotId, String commentaire) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> trouverDevoirOu404(devoirId, ctx.institutionId())
                        .then(devoirs.trouverDepot(depotId, devoirId, ctx.institutionId()))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Dépôt introuvable.")))
                        .map(depot -> depot.corriger(commentaire, ctx.utilisateurId(), Instant.now()))
                        .flatMap(devoirs::mettreAJourDepot));
    }

    private Mono<Devoir> trouverDevoirOu404(UUID devoirId, UUID institutionId) {
        return devoirs.trouverDevoir(devoirId, institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Devoir introuvable.")));
    }

    private static boolean estFormateurOuAdmin(ContexteInstitution ctx) {
        return ctx.aUnDe(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR);
    }

    private record ModificationDevoir(Devoir existant, Devoir modifie, Instant maintenant) {
    }
}
