package com.yowyob.teachingeducation.campus.application.port.out;

import com.yowyob.teachingeducation.campus.domain.EtatRessource;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface RessourceClasseRepositoryPort {

    Mono<RessourceClasse> enregistrer(RessourceClasse ressource);

    Mono<RessourceClasse> mettreAJour(RessourceClasse ressource);

    Mono<RessourceClasse> trouver(UUID ressourceId, UUID classeId, UUID institutionId);

    Flux<RessourceClasse> page(UUID classeId, UUID institutionId, PageDemandee page);

    Mono<Long> compter(UUID classeId, UUID institutionId);

    Flux<RessourceClasse> pageParEtat(UUID classeId, UUID institutionId, EtatRessource etat, PageDemandee page);

    Mono<Long> compterParEtat(UUID classeId, UUID institutionId, EtatRessource etat);

    Mono<Void> supprimer(UUID ressourceId, UUID classeId, UUID institutionId);
}