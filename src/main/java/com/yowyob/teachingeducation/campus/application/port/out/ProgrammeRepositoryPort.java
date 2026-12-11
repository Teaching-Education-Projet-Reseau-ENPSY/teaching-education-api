package com.yowyob.teachingeducation.campus.application.port.out;

import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.Matiere;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.UniteEnseignement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProgrammeRepositoryPort {

    Mono<Programme> enregistrer(Programme programme);

    Mono<Programme> mettreAJour(Programme programme);

    Mono<Programme> trouver(UUID programmeId, UUID institutionId);

    Mono<Boolean> existeVersion(UUID institutionId, UUID programmeOrigineId, int version);

    Flux<Programme> page(UUID institutionId, PageDemandee page);

    Mono<Long> compter(UUID institutionId);

    Flux<Programme> pageParEtat(UUID institutionId, EtatProgramme etat, PageDemandee page);

    Mono<Long> compterParEtat(UUID institutionId, EtatProgramme etat);

    Mono<UniteEnseignement> enregistrerUe(UniteEnseignement ue);

    Mono<UniteEnseignement> trouverUe(UUID ueId, UUID institutionId);

    Flux<UniteEnseignement> listerUes(UUID programmeId, UUID institutionId);

    Mono<Matiere> enregistrerMatiere(Matiere matiere);

    Mono<Matiere> trouverMatiere(UUID matiereId, UUID institutionId);

    Flux<Matiere> listerMatieres(UUID ueId, UUID institutionId);
}