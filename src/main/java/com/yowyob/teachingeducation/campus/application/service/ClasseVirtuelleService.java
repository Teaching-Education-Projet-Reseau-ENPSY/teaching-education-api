package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererClassesVirtuellesUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ClasseVirtuelleService implements GererClassesVirtuellesUseCase {

    private final ContexteRequete contexte;
    private final ClasseVirtuelleRepositoryPort classes;
    private final ProgrammeRepositoryPort programmes;
    private final InscriptionRepositoryPort inscriptions;
    private final GererAutorisationsUseCase autorisations;

    public ClasseVirtuelleService(
            ContexteRequete contexte,
            ClasseVirtuelleRepositoryPort classes,
            ProgrammeRepositoryPort programmes,
            InscriptionRepositoryPort inscriptions,
            GererAutorisationsUseCase autorisations) {
        this.contexte = contexte;
        this.classes = classes;
        this.programmes = programmes;
        this.inscriptions = inscriptions;
        this.autorisations = autorisations;
    }

    @Override
    public Mono<ClasseVirtuelle> creerClasse(CreerClasseCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierReferencesClasse(ctx.institutionId(), commande.programmeId(), commande.matiereId())
                        .map(programmeResolu -> ClasseVirtuelle.nouvelle(
                                ctx.institutionId(),
                                commande.nom(),
                                commande.anneeAcademique(),
                                programmeResolu.orElse(null),
                                commande.matiereId())))
                .flatMap(classes::enregistrer);
    }

    private Mono<Optional<UUID>> verifierReferencesClasse(UUID institutionId, UUID programmeId, UUID matiereId) {
        Mono<Optional<UUID>> verifProgramme = programmeId == null
                ? Mono.just(Optional.empty())
                : verifierProgrammePublie(institutionId, programmeId).thenReturn(Optional.of(programmeId));

        if (matiereId == null) {
            return verifProgramme;
        }

        return verifProgramme.then(programmes.trouverMatiere(matiereId, institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier(
                        "MATIERE_INTROUVABLE",
                        "La matière rattachée n'existe pas dans cette institution.")))
                .flatMap(mat -> programmes.trouverUe(mat.ueId(), institutionId)
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier(
                                "UE_INTROUVABLE",
                                "L'unité d'enseignement de la matière est introuvable.")))
                        .flatMap(ue -> {
                            if (programmeId != null && !programmeId.equals(ue.programmeId())) {
                                return Mono.error(new Erreurs.RegleMetier(
                                        "MATIERE_HORS_PROGRAMME",
                                        "La matière sélectionnée n'appartient pas au programme indiqué."));
                            }
                            return verifierProgrammePublie(institutionId, ue.programmeId())
                                    .thenReturn(Optional.of(ue.programmeId()));
                        })));
    }

    private Mono<Void> verifierProgrammePublie(UUID institutionId, UUID programmeId) {
        return programmes.trouver(programmeId, institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier(
                        "PROGRAMME_INTROUVABLE",
                        "Le programme rattaché n'existe pas dans cette institution.")))
                .flatMap(p -> p.etat() == EtatProgramme.PUBLIE
                        ? Mono.empty()
                        : Mono.error(new Erreurs.RegleMetier(
                                "PROGRAMME_NON_PUBLIE",
                                "Une classe virtuelle ne peut être rattachée qu'à un programme publié.")));
    }

    @Override
    public Mono<PageReponse<ClasseVirtuelle>> listerClasses(PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> {
                    if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
                        return PageReponse.de(
                                classes.page(ctx.institutionId(), page),
                                classes.compter(ctx.institutionId()),
                                page);
                    }
                    if (ctx.a(RoleCampus.FORMATEUR)) {
                        return PageReponse.de(
                                classes.pagePourMembre(ctx.institutionId(), ctx.utilisateurId(), page),
                                classes.compterPourMembre(ctx.institutionId(), ctx.utilisateurId()),
                                page);
                    }
                    return PageReponse.de(
                            classes.pagePourEtudiantActif(ctx.institutionId(), ctx.utilisateurId(), page),
                            classes.compterPourEtudiantActif(ctx.institutionId(), ctx.utilisateurId()),
                            page);
                });
    }

    @Override
    public Mono<ClasseVirtuelle> consulterClasse(UUID classeId) {
        return contexte.institution()
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> verifierAccesConsultation(ctx, c).thenReturn(c)));
    }

    @Override
    public Mono<ClasseVirtuelle> archiverClasse(UUID classeId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> classes.mettreAJour(c.archiver())));
    }

    @Override
    public Mono<ClasseMembre> ajouterMembre(UUID classeId, AjouterMembreCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> {
                            if (c.archivee()) {
                                return Mono.error(new Erreurs.RegleMetier("CLASSE_ARCHIVEE", "Impossible d'ajouter un membre à une classe archivée."));
                            }
                            return verifierAppartenanceEtRole(ctx.institutionId(), commande.utilisateurId(), commande.role())
                                    .then(verifierInscriptionActiveEtudiant(ctx.institutionId(), c, commande.utilisateurId().trim(), commande.role()))
                                    .then(classes.existeMembre(ctx.institutionId(), c.id(), commande.utilisateurId().trim(), commande.role()))
                                    .flatMap(existe -> existe
                                            ? Mono.error(new Erreurs.Conflit("MEMBRE_EXISTANT", "Cet utilisateur possède déjà ce rôle dans la classe."))
                                            : classes.enregistrerMembre(ClasseMembre.nouveau(ctx.institutionId(), c.id(), commande.utilisateurId().trim(), commande.role())));
                        }));
    }

    @Override
    public Flux<ClasseMembre> listerMembres(UUID classeId) {
        return contexte.institution()
                .flatMapMany(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMapMany(c -> verifierAccesConsultation(ctx, c)
                                .thenMany(classes.listerMembres(c.id(), ctx.institutionId()))));
    }

    @Override
    public Mono<Void> retirerMembre(UUID classeId, UUID membreId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> classes.retirerMembre(membreId, c.id(), ctx.institutionId())));
    }

    private Mono<Void> verifierAccesConsultation(ContexteInstitution ctx, ClasseVirtuelle classe) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.empty();
        }
        return classes.estMembre(ctx.institutionId(), classe.id(), ctx.utilisateurId())
                .flatMap(estMembre -> {
                    if (!estMembre) {
                        return Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas affecté ou membre de cette classe virtuelle."));
                    }
                    if (!ctx.a(RoleCampus.FORMATEUR) && classe.programmeId() != null) {
                        return inscriptions.existeInscriptionActive(ctx.institutionId(), ctx.utilisateurId(), classe.programmeId())
                                .flatMap(active -> active
                                        ? Mono.empty()
                                        : Mono.error(new Erreurs.AccesRefuse("Votre inscription à ce programme est suspendue ou inactive.")));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Void> verifierInscriptionActiveEtudiant(UUID institutionId, ClasseVirtuelle classe, String utilisateurId, RoleClasse role) {
        if (role != RoleClasse.ETUDIANT || classe.programmeId() == null) {
            return Mono.empty();
        }
        return inscriptions.existeInscriptionActive(institutionId, utilisateurId, classe.programmeId())
                .flatMap(active -> active
                        ? Mono.empty()
                        : Mono.error(new Erreurs.RegleMetier(
                                "ETUDIANT_NON_INSCRIT",
                                "L'étudiant doit disposer d'une inscription active au programme de cette classe.")));
    }

    private Mono<Void> verifierAppartenanceEtRole(UUID institutionId, String utilisateurId, RoleClasse roleDemande) {
        if (utilisateurId == null || utilisateurId.isBlank() || roleDemande == null) {
            return Mono.error(new Erreurs.RequeteInvalide("MEMBRE_INVALIDE", "Utilisateur et rôle sont obligatoires."));
        }
        RoleCampus roleAttendu = roleDemande == RoleClasse.FORMATEUR ? RoleCampus.FORMATEUR : RoleCampus.ETUDIANT;
        return autorisations.rolesDans(utilisateurId.trim(), institutionId)
                .flatMap(roles -> {
                    if (roles.isEmpty()) {
                        return Mono.error(new Erreurs.RegleMetier(
                                "UTILISATEUR_HORS_INSTITUTION",
                                "L'utilisateur n'appartient pas à cette institution."));
                    }
                    if (!roles.contains(roleAttendu)) {
                        return Mono.error(new Erreurs.RegleMetier(
                                "ROLE_CAMPUS_INCOMPATIBLE",
                                "L'utilisateur ne possède pas le rôle " + roleAttendu.name() + " dans l'institution."));
                    }
                    return Mono.empty();
                });
    }
}