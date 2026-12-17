package com.yowyob.teachingeducation.shared.autorisation.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.shared.autorisation.application.port.out.AutorisationRepositoryPort;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class AutorisationRepositoryAdapter implements AutorisationRepositoryPort {

    private final R2dbcEntityTemplate template;

    AutorisationRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria campus(UUID institutionId, String utilisateurId) {
        return where("institution_id").is(institutionId).and("utilisateur_id").is(utilisateurId);
    }

    @Override
    public Flux<RoleCampus> rolesCampus(String utilisateurId, UUID institutionId) {
        return template.select(RoleCampusEntity.class)
                .matching(query(campus(institutionId, utilisateurId)))
                .all()
                .map(e -> RoleCampus.valueOf(e.role()));
    }

    @Override
    public Flux<RoleDansInstitution> rolesCampusDe(String utilisateurId) {
        return template.select(RoleCampusEntity.class)
                .matching(query(where("utilisateur_id").is(utilisateurId)))
                .all()
                .map(e -> new RoleDansInstitution(e.institutionId(), RoleCampus.valueOf(e.role())));
    }

    @Override
    public Mono<Boolean> existe(UUID institutionId, String utilisateurId, RoleCampus role) {
        return template.exists(query(campus(institutionId, utilisateurId).and("role").is(role.name())),
                RoleCampusEntity.class);
    }

    @Override
    public Mono<Void> ajouter(UUID institutionId, String utilisateurId, RoleCampus role) {
        return template.insert(new RoleCampusEntity(UUID.randomUUID(), institutionId, utilisateurId, role.name(),
                Instant.now())).then();
    }

    @Override
    public Mono<Void> supprimer(UUID institutionId, String utilisateurId, RoleCampus role) {
        return template.delete(query(campus(institutionId, utilisateurId).and("role").is(role.name())),
                RoleCampusEntity.class).then();
    }

    @Override
    public Mono<Long> compter(UUID institutionId, RoleCampus role) {
        return template.count(query(where("institution_id").is(institutionId).and("role").is(role.name())),
                RoleCampusEntity.class);
    }

    @Override
    public Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role) {
        return template.select(RoleCampusEntity.class)
                .matching(query(where("institution_id").is(institutionId).and("role").is(role.name())))
                .all()
                .map(RoleCampusEntity::utilisateurId);
    }

    @Override
    public Flux<RolePlateforme> rolesPlateforme(String utilisateurId) {
        return template.select(RolePlateformeEntity.class)
                .matching(query(where("utilisateur_id").is(utilisateurId)))
                .all()
                .map(e -> RolePlateforme.valueOf(e.role()));
    }

    @Override
    public Flux<String> utilisateursPlateforme(RolePlateforme role) {
        return template.select(RolePlateformeEntity.class)
                .matching(query(where("role").is(role.name())))
                .all()
                .map(RolePlateformeEntity::utilisateurId);
    }

    @Override
    public Mono<Boolean> existePlateforme(String utilisateurId, RolePlateforme role) {
        return template.exists(query(where("utilisateur_id").is(utilisateurId).and("role").is(role.name())),
                RolePlateformeEntity.class);
    }

    @Override
    public Mono<Void> ajouterPlateforme(String utilisateurId, RolePlateforme role) {
        return template.insert(new RolePlateformeEntity(UUID.randomUUID(), utilisateurId, role.name(), Instant.now()))
                .then();
    }

    @Override
    public Mono<Void> supprimerPlateforme(String utilisateurId, RolePlateforme role) {
        return template.delete(query(where("utilisateur_id").is(utilisateurId).and("role").is(role.name())),
                RolePlateformeEntity.class).then();
    }
}
