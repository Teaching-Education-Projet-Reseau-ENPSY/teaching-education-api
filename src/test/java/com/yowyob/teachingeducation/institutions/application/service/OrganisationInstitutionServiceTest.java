package com.yowyob.teachingeducation.institutions.application.service;

import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionParOrganisationPort;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class OrganisationInstitutionServiceTest {

    @Mock
    InstitutionParOrganisationPort parOrganisation;
    @Mock
    InstitutionRepositoryPort institutions;

    @Test
    void organisationKernelDeLitLIdentifiantKernelDeLInstitution() {
        Institution institution = Institution.inscrire("ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni-1", List.of("arrete.pdf"), true, "admin-isl")
                .avecOrganisationKernel("org-kernel-1");
        when(institutions.trouver(institution.id())).thenReturn(Mono.just(institution));

        OrganisationInstitutionService service = new OrganisationInstitutionService(parOrganisation, institutions);

        StepVerifier.create(service.organisationKernelDe(institution.id()))
                .expectNext("org-kernel-1")
                .verifyComplete();
    }

    @Test
    void organisationKernelDeEstVideSiInstitutionInconnue() {
        UUID inconnue = UUID.randomUUID();
        when(institutions.trouver(inconnue)).thenReturn(Mono.empty());

        OrganisationInstitutionService service = new OrganisationInstitutionService(parOrganisation, institutions);

        StepVerifier.create(service.organisationKernelDe(inconnue))
                .verifyComplete();
    }
}
