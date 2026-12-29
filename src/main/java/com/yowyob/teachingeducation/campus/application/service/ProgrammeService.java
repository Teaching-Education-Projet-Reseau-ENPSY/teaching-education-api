package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererProgrammesUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeCoursRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.Matiere;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import com.yowyob.teachingeducation.campus.domain.UniteEnseignement;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ProgrammeService implements GererProgrammesUseCase {

    private final ContexteRequete contexte;
    private final ProgrammeRepositoryPort programmes;
    private final ProgrammeCoursRepositoryPort programmeCours;
    private final GererAutorisationsUseCase autorisations;
    private final TransactionalOperator transactions;

    public ProgrammeService(
            ContexteRequete contexte,
            ProgrammeRepositoryPort programmes,
            ProgrammeCoursRepositoryPort programmeCours,
            GererAutorisationsUseCase autorisations,
            TransactionalOperator transactions) {
        this.contexte = contexte;
        this.programmes = programmes;
        this.programmeCours = programmeCours;
        this.autorisations = autorisations;
        this.transactions = transactions;
    }

    @Override
    public Mono<Programme> creerProgramme(CreerProgrammeCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .map(ctx -> Programme.nouveau(ctx.institutionId(), commande.intitule(), commande.annee()))
                .flatMap(programmes::enregistrer);
    }

    @Override
    public Mono<PageReponse<Programme>> listerProgrammes(PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> {
                    if (ctx.aUnDe(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)) {
                        return PageReponse.de(
                                programmes.page(ctx.institutionId(), page),
                                programmes.compter(ctx.institutionId()),
                                page);
                    }
                    // Un étudiant ne voit que les programmes publiés
                    return PageReponse.de(
                            programmes.pageParEtat(ctx.institutionId(), EtatProgramme.PUBLIE, page),
                            programmes.compterParEtat(ctx.institutionId(), EtatProgramme.PUBLIE),
                            page);
                });
    }

    @Override
    public Mono<Programme> consulterProgramme(UUID programmeId) {
        return contexte.institution()
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> verifierVisibiliteProgramme(ctx, p).thenReturn(p)));
    }

    @Override
    public Mono<Programme> publierProgramme(UUID programmeId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> {
                            if (p.etat() == EtatProgramme.PUBLIE) {
                                return Mono.error(new Erreurs.RegleMetier("PROGRAMME_DEJA_PUBLIE", "Ce programme est déjà publié."));
                            }
                            return programmes.mettreAJour(p.publier());
                        }));
    }

    @Override
    public Mono<Programme> creerNouvelleVersion(UUID programmeId, NouvelleVersionCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(source -> {
                            if (source.etat() != EtatProgramme.PUBLIE) {
                                return Mono.error(new Erreurs.RegleMetier(
                                        "VERSION_RESERVEE_AU_PUBLIE",
                                        "Seul un programme publié peut faire l'objet d'une nouvelle version."));
                            }
                            Programme copie = source.nouvelleVersion(
                                    commande == null ? null : commande.intitule(),
                                    commande == null ? null : commande.annee());
                            return programmes.existeVersion(ctx.institutionId(), copie.programmeOrigineId(), copie.version())
                                    .flatMap(existe -> {
                                        if (existe) {
                                            return Mono.error(new Erreurs.Conflit(
                                                    "VERSION_PROGRAMME_EXISTANTE",
                                                    "La version " + copie.version() + " de ce programme existe déjà."));
                                        }
                                        return transactions.transactional(
                                                programmes.enregistrer(copie)
                                                        .flatMap(nouveauProg -> copierStructure(source, nouveauProg).thenReturn(nouveauProg)))
                                                .onErrorMap(
                                                        DataIntegrityViolationException.class,
                                                        e -> new Erreurs.Conflit(
                                                                "VERSION_PROGRAMME_EXISTANTE",
                                                                "La version " + copie.version() + " de ce programme existe déjà."));
                                    });
                        }));
    }

    private Mono<Void> copierStructure(Programme source, Programme cible) {
        Mono<Void> copierUes = programmes.listerUes(source.id(), source.institutionId())
                .concatMap(ueSource -> {
                    UniteEnseignement ueCopie = UniteEnseignement.nouvelle(
                            cible.institutionId(), cible.id(), ueSource.code(), ueSource.intitule(), ueSource.credits());
                    return programmes.enregistrerUe(ueCopie)
                            .flatMapMany(ueEnregistree -> programmes.listerMatieres(ueSource.id(), source.institutionId())
                                    .concatMap(matSource -> programmes.enregistrerMatiere(Matiere.nouvelle(
                                            cible.institutionId(),
                                            ueEnregistree.id(),
                                            matSource.formateurId(),
                                            matSource.intitule(),
                                            matSource.coefficient()))));
                })
                .then();
        Mono<Void> copierCours = programmeCours.listerParProgramme(source.id(), source.institutionId())
                .concatMap(lien -> programmeCours.enregistrer(
                        ProgrammeCours.nouveau(cible.institutionId(), cible.id(), lien.coursId())))
                .then();
        return copierUes.then(copierCours);
    }

    @Override
    public Mono<UniteEnseignement> ajouterUe(UUID programmeId, CreerUeCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> {
                            if (p.etat() != EtatProgramme.BROUILLON) {
                                return Mono.error(new Erreurs.RegleMetier(
                                        "PROGRAMME_NON_MODIFIABLE",
                                        "Un programme publié ou archivé ne peut plus être modifié ; créez une nouvelle version."));
                            }
                            return programmes.enregistrerUe(UniteEnseignement.nouvelle(
                                    ctx.institutionId(), p.id(), commande.code(), commande.intitule(), commande.credits()));
                        }));
    }

    @Override
    public Flux<UniteEnseignement> listerUes(UUID programmeId) {
        return contexte.institution()
                .flatMapMany(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> verifierVisibiliteProgramme(ctx, p).thenReturn(p))
                        .flatMapMany(p -> programmes.listerUes(p.id(), ctx.institutionId())));
    }

    @Override
    public Mono<Matiere> ajouterMatiere(UUID ueId, CreerMatiereCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouverUe(ueId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Unité d'enseignement introuvable.")))
                        .flatMap(ue -> programmes.trouver(ue.programmeId(), ctx.institutionId())
                                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                                .flatMap(p -> {
                                    if (p.etat() != EtatProgramme.BROUILLON) {
                                        return Mono.error(new Erreurs.RegleMetier(
                                                "PROGRAMME_NON_MODIFIABLE",
                                                "Un programme publié ou archivé ne peut plus être modifié ; créez une nouvelle version."));
                                    }
                                    return verifierFormateur(ctx.institutionId(), commande.formateurId())
                                            .then(Mono.defer(() -> programmes.enregistrerMatiere(Matiere.nouvelle(
                                                    ctx.institutionId(),
                                                    ue.id(),
                                                    commande.formateurId(),
                                                    commande.intitule(),
                                                    commande.coefficient()))));
                                })));
    }

    @Override
    public Flux<Matiere> listerMatieres(UUID ueId) {
        return contexte.institution()
                .flatMapMany(ctx -> programmes.trouverUe(ueId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Unité d'enseignement introuvable.")))
                        .flatMap(ue -> programmes.trouver(ue.programmeId(), ctx.institutionId())
                                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                                .flatMap(p -> verifierVisibiliteProgramme(ctx, p).thenReturn(ue)))
                        .flatMapMany(ue -> programmes.listerMatieres(ue.id(), ctx.institutionId())));
    }

    private Mono<Void> verifierVisibiliteProgramme(ContexteInstitution ctx, Programme programme) {
        if (ctx.aUnDe(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)) {
            return Mono.empty();
        }
        if (programme.etat() != EtatProgramme.PUBLIE) {
            return Mono.error(new Erreurs.AccesRefuse("Ce programme n'est pas encore publié."));
        }
        return Mono.empty();
    }

    private Mono<Void> verifierFormateur(UUID institutionId, String formateurId) {
        if (formateurId == null || formateurId.isBlank()) {
            return Mono.empty();
        }
        return autorisations.rolesDans(formateurId.trim(), institutionId)
                .flatMap(roles -> roles.contains(RoleCampus.FORMATEUR)
                        ? Mono.empty()
                        : Mono.error(new Erreurs.RegleMetier(
                                "FORMATEUR_INVALIDE",
                                "Le formateur affecté doit être membre de l'institution avec le rôle FORMATEUR.")));
    }
}