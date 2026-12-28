package com.yowyob.teachingeducation.institutions.application.port.in;

import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'entrée à destination des autres modules (M8) : à quelle institution appartient une organisation
 * Yowyob ? Sert à distinguer l'organisation d'une institution de l'organisation personnelle d'un formateur.
 */
public interface LireOrganisationInstitutionUseCase {

    /** L'institution dont c'est l'organisation Kernel ; vide si aucune (organisation personnelle, ou inconnue). */
    Mono<UUID> institutionDeOrganisation(String organisationKernelId);
}
