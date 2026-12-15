package com.yowyob.teachingeducation.institutions.application.port.in;

import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'entrée à destination des autres modules (M4, M5, M6, M8…) pour consulter l'état d'une
 * institution et bloquer les opérations campus lorsqu'elle est suspendue ou révoquée.
 */
public interface LireEtatInstitutionUseCase {

    Mono<EtatInstitution> etatDe(UUID institutionId);

    /** Vrai uniquement si l'institution existe et est à l'état {@link EtatInstitution#VERIFIEE}. */
    Mono<Boolean> estActive(UUID institutionId);

    /** Échoue (404 si absente, 422 sinon) si l'institution n'est pas à l'état {@link EtatInstitution#VERIFIEE}. */
    Mono<Void> exigerActive(UUID institutionId);
}
