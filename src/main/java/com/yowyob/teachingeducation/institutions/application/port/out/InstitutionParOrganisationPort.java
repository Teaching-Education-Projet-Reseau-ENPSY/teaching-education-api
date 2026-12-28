package com.yowyob.teachingeducation.institutions.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Lecture seule : l'institution liée à une organisation Kernel. */
public interface InstitutionParOrganisationPort {

    Mono<UUID> idParOrganisationKernel(String organisationKernelId);
}
