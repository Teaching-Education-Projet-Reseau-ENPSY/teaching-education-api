package com.yowyob.teachingeducation.institutions.application.port.in;

import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'entrée à destination des autres modules (M9) : organisation Kernel liée à une institution.
 * Le canal temps réel et les appels Kernel d'institution s'appuient sur cet identifiant, pas sur
 * l'UUID local.
 */
public interface LireOrganisationKernelInstitutionUseCase {

    /**
     * Organisation Kernel de l'institution ; vide si l'institution est inconnue ou pas encore liée.
     */
    Mono<String> organisationKernelDe(UUID institutionId);
}
