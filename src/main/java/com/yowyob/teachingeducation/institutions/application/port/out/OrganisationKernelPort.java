package com.yowyob.teachingeducation.institutions.application.port.out;

import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import reactor.core.publisher.Mono;

/**
 * Synchronisation des institutions avec le core ORGANIZATION du Kernel Yowyob.
 */
public interface OrganisationKernelPort {

    Mono<String> creerOrganisation(Institution institution, KernelAppel appel);

    Mono<Void> approuver(String organisationKernelId);

    Mono<Void> refuser(String organisationKernelId, String motif);

    Mono<Void> suspendre(String organisationKernelId, String motif);

    Mono<Void> retablir(String organisationKernelId);

    Mono<Void> fermer(String organisationKernelId, String motif);
}
