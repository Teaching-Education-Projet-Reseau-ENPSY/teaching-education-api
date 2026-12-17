package com.yowyob.teachingeducation.campus.application.port.out;

import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ClasseVirtuelleRepositoryPort {

    Mono<ClasseVirtuelle> enregistrer(ClasseVirtuelle classe);

    Mono<ClasseVirtuelle> mettreAJour(ClasseVirtuelle classe);

    Mono<ClasseVirtuelle> trouver(UUID classeId, UUID institutionId);

    Flux<ClasseVirtuelle> page(UUID institutionId, PageDemandee page);

    Mono<Long> compter(UUID institutionId);

    Flux<ClasseVirtuelle> pagePourMembre(UUID institutionId, String utilisateurId, PageDemandee page);

    Mono<Long> compterPourMembre(UUID institutionId, String utilisateurId);

    Flux<ClasseVirtuelle> pagePourEtudiantActif(UUID institutionId, String etudiantId, PageDemandee page);

    Mono<Long> compterPourEtudiantActif(UUID institutionId, String etudiantId);

    Mono<ClasseMembre> enregistrerMembre(ClasseMembre membre);

    Mono<Boolean> existeMembre(UUID institutionId, UUID classeId, String utilisateurId, RoleClasse role);

    Mono<Boolean> estMembre(UUID institutionId, UUID classeId, String utilisateurId);

    Flux<ClasseMembre> listerMembres(UUID classeId, UUID institutionId);

    Mono<Void> retirerMembre(UUID membreId, UUID classeId, UUID institutionId);

    Mono<Void> retirerMembreDesClassesDuProgramme(UUID institutionId, UUID programmeId, String utilisateurId);
}