package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Mandats de certification d'un cours PUBLIC par une institution (TE-14-52), issus des partenariats
 * de M8 (RF-PAR-02). Adaptateur PROVISOIRE tant que M8 ne les expose pas : aucun mandat.
 */
public interface MandatsCertificationPort {

    /** L'institution a-t-elle, à cette date, un mandat pour certifier ce cours public ? */
    Mono<Boolean> aMandat(UUID institutionId, UUID coursId, Instant date);
}
