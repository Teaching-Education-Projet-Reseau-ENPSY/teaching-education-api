package com.yowyob.teachingeducation.institutions.application.port.in;

import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * File de vérification et cycle de vie d'une institution pour l'administrateur de la plateforme
 * (CU04, CU05).
 */
public interface GererVerificationInstitutionUseCase {

    Mono<PageReponse<Institution>> fileVerification(PageDemandee page);

    Mono<PageReponse<Institution>> lister(EtatInstitution etat, PageDemandee page);

    Mono<Institution> verifier(UUID institutionId, DecisionVerification decision, String motif);

    Mono<Institution> suspendre(UUID institutionId, String motif);

    Mono<Institution> retablir(UUID institutionId);

    Mono<Institution> demanderRevocation(UUID institutionId, String motif);

    Mono<Institution> confirmerRevocation(UUID institutionId, boolean confirme);

    Flux<TransitionInstitution> historique(UUID institutionId);
}
