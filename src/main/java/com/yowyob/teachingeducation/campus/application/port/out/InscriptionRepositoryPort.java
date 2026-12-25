package com.yowyob.teachingeducation.campus.application.port.out;

import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface InscriptionRepositoryPort {

    Mono<Inscription> enregistrer(Inscription inscription);

    Mono<Inscription> mettreAJour(Inscription inscription);

    Mono<Boolean> mettreAJourSiEtat(Inscription inscription, EtatInscription etatAttendu);

    Mono<Inscription> trouver(UUID inscriptionId, UUID institutionId);

    Mono<Inscription> trouverParEtudiantEtProgramme(UUID institutionId, String etudiantId, UUID programmeId);

    Mono<Boolean> existeInscription(UUID institutionId, String etudiantId, UUID programmeId);

    Mono<Boolean> existeInscriptionActive(UUID institutionId, String etudiantId, UUID programmeId);

    Flux<Inscription> pageParProgramme(UUID institutionId, UUID programmeId, PageDemandee page);

    Mono<Long> compterParProgramme(UUID institutionId, UUID programmeId);
}