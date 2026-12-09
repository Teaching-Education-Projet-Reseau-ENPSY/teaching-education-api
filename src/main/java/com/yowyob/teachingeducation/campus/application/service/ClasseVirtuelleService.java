package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererClassesVirtuellesUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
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
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ClasseVirtuelleService implements GererClassesVirtuellesUseCase {

    private final ContexteRequete contexte;
    private final ClasseVirtuelleRepositoryPort classes;
    private final ProgrammeRepositoryPort programmes;
    private final GererAutorisationsUseCase autorisations;

    public ClasseVirtuelleService(
            ContexteRequete contexte,
            ClasseVirtuelleRepositoryPort classes,
            ProgrammeRepositoryPort programmes,
            GererAutorisationsUseCase autorisations) {
        this.contexte = contexte;
        this.classes = classes;
        this.programmes = programmes;
        this.autorisations = autorisations;
    }

    @Override
    public Mono<ClasseVirtuelle> creerClasse(CreerClasseCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierReferencesClasse(ctx.institutionId(), commande.programmeId(), commande.matiereId())
                        .thenReturn(ClasseVirtuelle.nouvelle(
                                ctx.institutionId(),
                                commande.nom(),
                                commande.anneeAcademique(),
                                commande.programmeId(),
                                commande.matiereId())))
                .flatMap(classes::enregistrer);
    }

    private Mono<Void> verifierReferencesClasse(UUID institutionId, UUID programmeId, UUID matiereId) {
        Mono<Void> verifProgramme = programmeId == null
                ? Mono.empty()
                : programmes.trouver(programmeId, institutionId)
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier(
                                "PROGRAMME_INTROUVABLE",
                                "Le programme rattaché n'existe pas dans cette institution.")))
                        .flatMap(p -> p.etat() == EtatProgramme.PUBLIE
                                ? Mono.empty()
                                : Mono.error(new Erreurs.RegleMetier(
                                        "PROGRAMME_NON_PUBLIE",
                                        "Une classe virtuelle ne peut être rattachée qu'à un programme publié.")));

        Mono<Void> verifMatiere = matiereId == null
                ? Mono.empty()
                : programmes.trouverMatiere(matiereId, institutionId)
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier(
                                "MATIERE_INTROUVABLE",
                                "La matière rattachée n'existe pas dans cette institution.")))
                        .flatMap(mat -> programmeId == null
                                ? Mono.empty()
                                : programmes.trouverUe(mat.ueId(), institutionId)
                                        .flatMap(ue -> programmeId.equals(ue.programmeId())
                                                ? Mono.empty()
                                                : Mono.error(new Erreurs.RegleMetier(
                                                        "MATIERE_HORS_PROGRAMME",
                                                        "La matière sélectionnée n'appartient pas au programme indiqué."))));

        return verifProgramme.then(verifMatiere);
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
                    // Formateur et étudiant ne voient que les classes auxquelles ils sont affectés/membres
                    return PageReponse.de(
                            classes.pagePourMembre(ctx.institutionId(), ctx.utilisateurId(), page),
                            classes.compterPourMembre(ctx.institutionId(), ctx.utilisateurId()),
                            page);
                });
    }

    @Override
    public Mono<ClasseVirtuelle> consulterClasse(UUID classeId) {
        return contexte.institution()
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> verifierAccesConsultation(ctx, c.id()).thenReturn(c)));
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
                                    .then(classes.existeMembre(ctx.institutionId(), c.id(), commande.utilisateurId(), commande.role()))
                                    .flatMap(existe -> existe
                                            ? Mono.error(new Erreurs.Conflit("MEMBRE_EXISTANT", "Cet utilisateur possède déjà ce rôle dans la classe."))
                                            : classes.enregistrerMembre(ClasseMembre.nouveau(ctx.institutionId(), c.id(), commande.utilisateurId(), commande.role())));
                        }));
    }

    @Override
    public Flux<ClasseMembre> listerMembres(UUID classeId) {
        return contexte.institution()
                .flatMapMany(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMapMany(c -> verifierAccesConsultation(ctx, c.id())
                                .thenMany(classes.listerMembres(c.id(), ctx.institutionId()))));
    }

    @Override
    public Mono<Void> retirerMembre(UUID classeId, UUID membreId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> classes.retirerMembre(membreId, c.id(), ctx.institutionId())));
    }

    private Mono<Void> verifierAccesConsultation(ContexteInstitution ctx, UUID classeId) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.empty();
        }
        return classes.estMembre(ctx.institutionId(), classeId, ctx.utilisateurId())
                .flatMap(estMembre -> estMembre
                        ? Mono.empty()
                        : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas affecté ou membre de cette classe virtuelle.")));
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