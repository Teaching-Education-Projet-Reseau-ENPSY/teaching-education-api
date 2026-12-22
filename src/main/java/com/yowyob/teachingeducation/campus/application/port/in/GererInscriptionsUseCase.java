package com.yowyob.teachingeducation.campus.application.port.in;

import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface GererInscriptionsUseCase {

    Mono<Inscription> inscrire(InscrireEtudiantCommande commande);

    Mono<PageReponse<Inscription>> listerParProgramme(UUID programmeId, PageDemandee page);

    Mono<Inscription> changerEtat(UUID inscriptionId, EtatInscription nouvelEtat);

    record InscrireEtudiantCommande(String etudiantId, UUID programmeId) {
    }
}