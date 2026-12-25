package com.yowyob.teachingeducation.institutions.application.port.out;

import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Persistance des institutions, de leurs pièces et de leur journal de décisions.
 */
public interface InstitutionRepositoryPort {

    Mono<Institution> creer(Institution institution);

    Mono<Institution> mettreAJour(Institution institution);

    Mono<Institution> mettreAJourSiEtat(Institution institution, EtatInstitution etatLu, Instant modifieeLeLue);

    Mono<Void> lierOrganisationKernelSiAbsente(UUID institutionId, String organisationKernelId);

    Mono<Void> marquerKycVerifie(UUID institutionId);

    Mono<Institution> trouver(UUID institutionId);

    Mono<Boolean> existeParEmail(String emailInstitutionnel);

    Mono<Boolean> existeParCode(String code);

    Flux<Institution> fileEnAttente(PageDemandee page);

    Mono<Long> compterFileEnAttente();

    Flux<Institution> pageParEtat(EtatInstitution etat, PageDemandee page);

    Flux<Institution> sansOrganisationKernel();

    Mono<Long> compterParEtat(EtatInstitution etat);

    Mono<Void> enregistrerTransition(TransitionInstitution transition);

    Flux<TransitionInstitution> historique(UUID institutionId);
}
