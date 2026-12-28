package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionParOrganisationPort;
import java.util.UUID;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class InstitutionParOrganisationAdapter implements InstitutionParOrganisationPort {

    private final R2dbcEntityTemplate template;

    InstitutionParOrganisationAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<UUID> idParOrganisationKernel(String organisationKernelId) {
        if (organisationKernelId == null || organisationKernelId.isBlank()) {
            return Mono.empty();
        }
        return template.selectOne(query(where("organisation_kernel_id").is(organisationKernelId)),
                        InstitutionEntity.class)
                .map(InstitutionEntity::id);
    }
}
