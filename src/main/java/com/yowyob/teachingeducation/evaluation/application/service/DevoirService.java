package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererDevoirsUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.DevoirRepositoryPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.InscriptionsCampusPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.NotificationEvaluationPort;
import com.yowyob.teachingeducation.evaluation.domain.DepotDevoir;
import com.yowyob.teachingeducation.evaluation.domain.Devoir;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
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
    private final InscriptionsCampusPort inscriptions;
    private final GererFichiersUseCase fichiers;

    public DevoirService(ContexteRequete contexte, DevoirRepositoryPort devoirs,
            NotificationEvaluationPort notifications, InscriptionsCampusPort inscriptions,
            GererFichiersUseCase fichiers) {
        this.contexte = contexte;
        this.devoirs = devoirs;
        this.notifications = notifications;
        this.inscriptions = inscriptions;
        this.fichiers = fichiers;
    }

    @Override
    public Mono<Devoir> creer(CreerDevoirCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierEnseigne(ctx, commande.matiereId())
                        .then(Mono.fromSupplier(() -> Devoir.nouveau(ctx.institutionId(), commande.matiereId(),
                                commande.titre(), commande.consignes(), commande.dateLimite(),
                                commande.tailleMaxOctets(), commande.typesAutorises(), ctx.utilisateurId())))
                        .flatMap(devoirs::creerDevoir));
    }

    @Override
    @Transactional
    public Mono<Devoir> modifier(UUID devoirId, ModifierDevoirCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> trouverDevoirEnseigneOu403(devoirId, ctx)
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
                .flatMap(ctx -> trouverDevoirEnseigneOu403(devoirId, ctx)
                        .flatMap(d -> EvaluationErreurs.executer(() -> d.publier(Instant.now())))
                        .flatMap(devoirs::mettreAJourDevoir)
                        .flatMap(publie -> notifications
                                .notifierDevoirPublie(ctx.institutionId(), publie.id(), publie.matiereId(), publie.titre())
                                .thenReturn(publie)));
    }

    @Override
    public Mono<Devoir> fermer(UUID devoirId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> trouverDevoirEnseigneOu403(devoirId, ctx)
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
                        .flatMap(devoir -> verifierInscrit(ctx, devoir.matiereId())
                                .then(verifierFichierDepose(commande.fichierId()))
                                .then(devoirs.compterTentativesEtudiant(
                                        devoirId, ctx.utilisateurId(), ctx.institutionId()))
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
                .flatMap(ctx -> trouverDevoirEnseigneOu403(devoirId, ctx)
                        .then(devoirs.trouverDepot(depotId, devoirId, ctx.institutionId()))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Dépôt introuvable.")))
                        .map(depot -> depot.corriger(commentaire, ctx.utilisateurId(), Instant.now()))
                        .flatMap(devoirs::mettreAJourDepot));
    }

    private Mono<Devoir> trouverDevoirEnseigneOu403(UUID devoirId, ContexteInstitution ctx) {
        return trouverDevoirOu404(devoirId, ctx.institutionId())
                .flatMap(devoir -> verifierEnseigne(ctx, devoir.matiereId()).thenReturn(devoir));
    }

    private Mono<Void> verifierEnseigne(ContexteInstitution ctx, UUID matiereId) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.empty();
        }
        return inscriptions.enseigne(ctx.institutionId(), ctx.utilisateurId(), matiereId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(() -> new Erreurs.AccesRefuse(
                        "MATIERE_NON_ENSEIGNEE", "Vous n'enseignez pas cette matière.")))
                .then();
    }

    private Mono<Void> verifierInscrit(ContexteInstitution ctx, UUID matiereId) {
        return inscriptions.estInscrit(ctx.institutionId(), ctx.utilisateurId(), matiereId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(() -> new Erreurs.AccesRefuse(
                        "MATIERE_NON_SUIVIE", "Vous n'êtes pas inscrit à cette matière.")))
                .then();
    }

    /** Le fichier d'un dépôt doit exister dans la façade FILE et appartenir à l'étudiant (ou à son institution). */
    private Mono<Void> verifierFichierDepose(String fichierId) {
        if (fichierId == null || fichierId.isBlank()) {
            return Mono.empty();
        }
        UUID id;
        try {
            id = UUID.fromString(fichierId.trim());
        } catch (IllegalArgumentException e) {
            return Mono.error(new Erreurs.RequeteInvalide("FICHIER_INVALIDE",
                    "L'identifiant du fichier déposé n'est pas valide."));
        }
        return fichiers.consulter(id).then();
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
