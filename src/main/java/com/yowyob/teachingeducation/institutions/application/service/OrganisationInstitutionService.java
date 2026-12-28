package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionParOrganisationPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class OrganisationInstitutionService implements LireOrganisationInstitutionUseCase {

    private final InstitutionParOrganisationPort depot;

    public OrganisationInstitutionService(InstitutionParOrganisationPort depot) {
        this.depot = depot;
    }

    @Override
    public Mono<UUID> institutionDeOrganisation(String organisationKernelId) {
        return depot.idParOrganisationKernel(organisationKernelId);
    }
}
