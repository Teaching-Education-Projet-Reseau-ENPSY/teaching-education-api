package com.yowyob.teachingeducation.vente.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Organisations Yowyob connues du module institutions (M3), lues par son port d'entrée, pas par HTTP. */
public interface OrganisationsPort {

    /** Organisation Kernel ({@code organisationKernelId}) d'une institution ; vide si inconnue. */
    Mono<String> organisationDeLInstitution(UUID institutionId);

    /** Cette organisation est-elle celle d'une institution (et non l'organisation personnelle d'un formateur) ? */
    Mono<Boolean> estUneInstitution(String organisationId);
}
