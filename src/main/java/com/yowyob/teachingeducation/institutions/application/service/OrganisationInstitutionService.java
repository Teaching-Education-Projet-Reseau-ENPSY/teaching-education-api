package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationKernelInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionParOrganisationPort;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class OrganisationInstitutionService
        implements LireOrganisationInstitutionUseCase, LireOrganisationKernelInstitutionUseCase {

    private final InstitutionParOrganisationPort depot;
    private final InstitutionRepositoryPort institutions;

    public OrganisationInstitutionService(InstitutionParOrganisationPort depot,
            InstitutionRepositoryPort institutions) {
        this.depot = depot;
        this.institutions = institutions;
    }

    @Override
    public Mono<UUID> institutionDeOrganisation(String organisationKernelId) {
        return depot.idParOrganisationKernel(organisationKernelId);
    }

    @Override
    public Mono<String> organisationKernelDe(UUID institutionId) {
        if (institutionId == null) {
            return Mono.empty();
        }
        return institutions.trouver(institutionId)
                .mapNotNull(Institution::organisationKernelId)
                .filter(id -> !id.isBlank());
    }
}
