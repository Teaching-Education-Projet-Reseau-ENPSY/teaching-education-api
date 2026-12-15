package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class SuspensionRepositoryAdapter implements SuspensionRepositoryPort {

    private final R2dbcEntityTemplate template;

    SuspensionRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<Suspension> enregistrer(Suspension suspension) {
        SuspensionEntity entite = versEntite(suspension);
        return template.selectOne(query(where("id").is(suspension.id())), SuspensionEntity.class)
                .flatMap(existante -> template.update(entite))
                .switchIfEmpty(template.insert(entite))
                .map(SuspensionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Suspension> trouver(UUID id) {
        return template.selectOne(query(where("id").is(id)), SuspensionEntity.class)
                .map(SuspensionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Suspension> activeDe(String utilisateurId) {
        return template.selectOne(query(where("utilisateur_id").is(utilisateurId).and("fin").isNull()),
                SuspensionEntity.class).map(SuspensionRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Suspension> page(boolean activesSeulement, PageDemandee page) {
        Criteria filtre = activesSeulement ? where("fin").isNull() : Criteria.empty();
        return template.select(SuspensionEntity.class)
                .matching(query(filtre)
                        .sort(Sort.by(Sort.Order.desc("debut"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(SuspensionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(boolean activesSeulement) {
        Criteria filtre = activesSeulement ? where("fin").isNull() : Criteria.empty();
        return template.count(query(filtre), SuspensionEntity.class);
    }

    private static SuspensionEntity versEntite(Suspension s) {
        return new SuspensionEntity(s.id(), s.utilisateurId(), s.motif(), s.auteurId(), s.debut(), s.fin());
    }

    private static Suspension versDomaine(SuspensionEntity e) {
        return new Suspension(e.id(), e.utilisateurId(), e.motif(), e.auteurId(), e.debut(), e.fin());
    }
}
