package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererClassesVirtuellesUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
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

    public ClasseVirtuelleService(ContexteRequete contexte, ClasseVirtuelleRepositoryPort classes) {
        this.contexte = contexte;
        this.classes = classes;
    }

    @Override
    public Mono<ClasseVirtuelle> creerClasse(CreerClasseCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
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
                .flatMap(ctx -> PageReponse.de(
                        classes.page(ctx.institutionId(), page),
                        classes.compter(ctx.institutionId()),
                        page));
    }

    @Override
    public Mono<ClasseVirtuelle> consulterClasse(UUID classeId) {
        return contexte.institution()
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")));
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
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> {
                            if (c.archivee()) {
                                return Mono.error(new Erreurs.RegleMetier("CLASSE_ARCHIVEE", "Impossible d'ajouter un membre à une classe archivée."));
                            }
                            return classes.existeMembre(ctx.institutionId(), c.id(), commande.utilisateurId(), commande.role())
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
                        .flatMapMany(c -> classes.listerMembres(c.id(), ctx.institutionId())));
    }

    @Override
    public Mono<Void> retirerMembre(UUID classeId, UUID membreId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> classes.retirerMembre(membreId, c.id(), ctx.institutionId())));
    }
}