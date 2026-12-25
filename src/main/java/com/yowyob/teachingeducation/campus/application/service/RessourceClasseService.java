package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererRessourcesClasseUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.NotificationClassePort;
import com.yowyob.teachingeducation.campus.application.port.out.RessourceClasseRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.campus.domain.EtatRessource;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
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
    private final InscriptionRepositoryPort inscriptions;
    private final NotificationClassePort notifications;
    private final GererFichiersUseCase fichiers;

    public RessourceClasseService(
            ContexteRequete contexte,
            ClasseVirtuelleRepositoryPort classes,
            RessourceClasseRepositoryPort ressources,
            InscriptionRepositoryPort inscriptions,
            NotificationClassePort notifications,
            GererFichiersUseCase fichiers) {
        this.contexte = contexte;
        this.classes = classes;
        this.ressources = ressources;
        this.inscriptions = inscriptions;
        this.notifications = notifications;
        this.fichiers = fichiers;
    }

    @Override
    public Mono<RessourceClasse> ajouterRessource(UUID classeId, CreerRessourceCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> verifierEditionClasse(ctx, classeId)
                        .then(verifierFichier(commande.fichierId()))
                        .flatMap(fichierValide -> ressources.enregistrer(RessourceClasse.nouvelle(
                                ctx.institutionId(),
                                classeId,
                                commande.titre(),
                                commande.type(),
                                commande.echeance(),
                                fichierValide.isEmpty() ? null : fichierValide))));
    }

    private Mono<String> verifierFichier(String fichierId) {
        if (fichierId == null || fichierId.isBlank()) {
            return Mono.just("");
        }
        String normalise = fichierId.trim();
        UUID uuid;
        try {
            uuid = UUID.fromString(normalise);
        } catch (IllegalArgumentException e) {
            return Mono.error(new Erreurs.RequeteInvalide(
                    "FICHIER_INVALIDE",
                    "L'identifiant du fichier joint doit être un UUID valide."));
        }
        return fichiers.consulter(uuid)
                .flatMap(f -> {
                    if (f.usage() != UsageFichier.RESSOURCE_CAMPUS) {
                        return Mono.error(new Erreurs.RequeteInvalide(
                                "USAGE_FICHIER_INVALIDE",
                                "Le fichier joint doit avoir l'usage RESSOURCE_CAMPUS."));
                    }
                    return Mono.just(f.id().toString());
                });
    }

    @Override
    public Mono<PageReponse<RessourceClasse>> listerRessources(UUID classeId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> verifierLectureClasse(ctx, c)
                                .flatMap(seulementPubliees -> seulementPubliees
                                        ? PageReponse.de(
                                                ressources.pageParEtat(c.id(), ctx.institutionId(), EtatRessource.PUBLIEE, page),
                                                ressources.compterParEtat(c.id(), ctx.institutionId(), EtatRessource.PUBLIEE),
                                                page)
                                        : PageReponse.de(
                                                ressources.page(c.id(), ctx.institutionId(), page),
                                                ressources.compter(c.id(), ctx.institutionId()),
                                                page))));
    }

    @Override
    public Mono<RessourceClasse> publierRessource(UUID classeId, UUID ressourceId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> verifierEditionClasse(ctx, classeId)
                        .flatMap(classe -> ressources.trouver(ressourceId, classeId, ctx.institutionId())
                                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Ressource pédagogique introuvable.")))
                                .flatMap(r -> ressources.mettreAJour(r.publier()))
                                .flatMap(publiee -> notifierEtudiantsActifs(ctx.institutionId(), classe, publiee).thenReturn(publiee))));
    }

    @Override
    public Mono<Void> supprimerRessource(UUID classeId, UUID ressourceId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> verifierEditionClasse(ctx, classeId)
                        .then(ressources.trouver(ressourceId, classeId, ctx.institutionId()))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Ressource pédagogique introuvable.")))
                        .flatMap(r -> ressources.supprimer(r.id(), classeId, ctx.institutionId())));
    }

    private Mono<ClasseVirtuelle> verifierEditionClasse(ContexteInstitution ctx, UUID classeId) {
        return classes.trouver(classeId, ctx.institutionId())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                .flatMap(c -> {
                    if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
                        return Mono.just(c);
                    }
                    return classes.existeMembre(ctx.institutionId(), c.id(), ctx.utilisateurId(), RoleClasse.FORMATEUR)
                            .flatMap(affecte -> affecte
                                    ? Mono.just(c)
                                    : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas affecté comme formateur sur cette classe.")));
                });
    }

    private Mono<Boolean> verifierLectureClasse(ContexteInstitution ctx, ClasseVirtuelle classe) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.just(false);
        }
        if (ctx.a(RoleCampus.FORMATEUR)) {
            return classes.existeMembre(ctx.institutionId(), classe.id(), ctx.utilisateurId(), RoleClasse.FORMATEUR)
                    .flatMap(affecte -> affecte
                            ? Mono.just(false)
                            : Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas affecté comme formateur sur cette classe.")));
        }
        return classes.estMembre(ctx.institutionId(), classe.id(), ctx.utilisateurId())
                .flatMap(membre -> {
                    if (!membre) {
                        return Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas inscrit dans cette classe virtuelle."));
                    }
                    if (classe.programmeId() != null) {
                        return inscriptions.existeInscriptionActive(ctx.institutionId(), ctx.utilisateurId(), classe.programmeId())
                                .flatMap(active -> active
                                        ? Mono.just(true)
                                        : Mono.error(new Erreurs.AccesRefuse("Votre inscription à ce programme est suspendue ou inactive.")));
                    }
                    return Mono.just(true);
                });
    }

    private Mono<Void> notifierEtudiantsActifs(UUID institutionId, ClasseVirtuelle classe, RessourceClasse ressource) {
        return classes.listerMembres(classe.id(), institutionId)
                .filter(membre -> membre.role() == RoleClasse.ETUDIANT)
                .map(ClasseMembre::utilisateurId)
                .distinct()
                .filterWhen(etudiantId -> classe.programmeId() == null
                        ? Mono.just(true)
                        : inscriptions.existeInscriptionActive(institutionId, etudiantId, classe.programmeId()))
                .collectList()
                .flatMap(destinataires -> destinataires.isEmpty()
                        ? Mono.empty()
                        : notifications.notifierPublicationRessource(institutionId, classe.id(), ressource, destinataires));
    }
}