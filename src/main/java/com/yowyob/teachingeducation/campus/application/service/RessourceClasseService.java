package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererRessourcesClasseUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.RessourceClasseRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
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

    public RessourceClasseService(
            ContexteRequete contexte,
            ClasseVirtuelleRepositoryPort classes,
            RessourceClasseRepositoryPort ressources) {
        this.contexte = contexte;
        this.classes = classes;
        this.ressources = ressources;
    }

    @Override
    public Mono<RessourceClasse> ajouterRessource(UUID classeId, CreerRessourceCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .map(c -> RessourceClasse.nouvelle(
                                ctx.institutionId(),
                                c.id(),
                                commande.titre(),
                                commande.type(),
                                commande.echeance(),
                                commande.fichierId()))
                        .flatMap(ressources::enregistrer));
    }

    @Override
    public Mono<PageReponse<RessourceClasse>> listerRessources(UUID classeId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> classes.trouver(classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Classe virtuelle introuvable.")))
                        .flatMap(c -> PageReponse.de(
                                ressources.page(c.id(), ctx.institutionId(), page),
                                ressources.compter(c.id(), ctx.institutionId()),
                                page)));
    }

    @Override
    public Mono<RessourceClasse> publierRessource(UUID classeId, UUID ressourceId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> ressources.trouver(ressourceId, classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Ressource introuvable.")))
                        .flatMap(r -> ressources.mettreAJour(r.publier())));
    }

    @Override
    public Mono<Void> supprimerRessource(UUID classeId, UUID ressourceId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> ressources.trouver(ressourceId, classeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Ressource introuvable.")))
                        .flatMap(r -> ressources.supprimer(r.id(), classeId, ctx.institutionId())));
    }
}