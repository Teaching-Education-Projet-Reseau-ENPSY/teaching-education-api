package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererClassesVirtuellesUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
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
    private final GererAutorisationsUseCase autorisations;

    public ClasseVirtuelleService(
            ContexteRequete contexte,
            ClasseVirtuelleRepositoryPort classes,
            GererAutorisationsUseCase autorisations) {
        this.contexte = contexte;
        this.classes = classes;
        this.autorisations = autorisations;
    }

    @Override
    public Mono<ClasseVirtuelle> creerClasse(CreerClasseCommande commande) {
        // CU15 : seul l'administrateur d'institution crée une classe virtuelle
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .map(ctx -> ClasseVirtuelle.nouvelle(
                        ctx.institutionId(),
                        commande.nom(),
                        commande.anneeAcademique(),
                        commande.programmeId(),
                        commande.matiereId()))
                .flatMap(classes::enregistrer);
    }

    @Override
    public Mono<PageReponse<ClasseVirtuelle>> listerClasses(PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> {
                    if (ctx.aUnDe(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)) {
                        return PageReponse.de(
                                classes.page(ctx.institutionId(), page),
                                classes.compter(ctx.institutionId()),
                                page);
                    }
                    // CU18 : un étudiant ne voit que les classes dont il est membre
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
        // CU15 : seul l'administrateur d'institution ajoute des membres ou affecte des formateurs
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
        // CU15 : seul l'administrateur d'institution retire des membres
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> classes.retirerMembre(membreId, c.id(), ctx.institutionId())));
    }

    private Mono<Void> verifierAccesConsultation(ContexteInstitution ctx, UUID classeId) {
        if (ctx.aUnDe(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)) {
            return Mono.empty();
        }
        return classes.estMembre(ctx.institutionId(), classeId, ctx.utilisateurId())
                .flatMap(estMembre -> estMembre
                        ? Mono.empty()
                        : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas membre de cette classe virtuelle.")));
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