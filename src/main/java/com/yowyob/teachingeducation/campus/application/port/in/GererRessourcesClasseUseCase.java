package com.yowyob.teachingeducation.campus.application.port.in;

import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.campus.domain.TypeRessource;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.LocalDate;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface GererRessourcesClasseUseCase {

    Mono<RessourceClasse> ajouterRessource(UUID classeId, CreerRessourceCommande commande);

    Mono<PageReponse<RessourceClasse>> listerRessources(UUID classeId, PageDemandee page);

    Mono<RessourceClasse> publierRessource(UUID classeId, UUID ressourceId);

    Mono<Void> supprimerRessource(UUID classeId, UUID ressourceId);

    record CreerRessourceCommande(String titre, TypeRessource type, LocalDate echeance, String fichierId) {
    }
}
