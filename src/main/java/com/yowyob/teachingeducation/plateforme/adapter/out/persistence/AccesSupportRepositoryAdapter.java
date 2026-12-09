package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.AccesSupportRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class AccesSupportRepositoryAdapter implements AccesSupportRepositoryPort {

    private final R2dbcEntityTemplate template;

    AccesSupportRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<AccesSupport> enregistrer(AccesSupport acces) {
        AccesSupportEntity entite = versEntite(acces);
        return template.selectOne(query(where("id").is(acces.id())), AccesSupportEntity.class)
                .flatMap(e -> template.update(entite))
                .switchIfEmpty(template.insert(entite))
                .map(AccesSupportRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<AccesSupport> trouver(UUID id) {
        return template.selectOne(query(where("id").is(id)), AccesSupportEntity.class)
                .map(AccesSupportRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<AccesSupport> pageInstitution(UUID institutionId, PageDemandee page) {
        return template.select(AccesSupportEntity.class)
                .matching(query(where("institution_id").is(institutionId))
                        .sort(Sort.by(Sort.Order.desc("demande_le")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(AccesSupportRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterInstitution(UUID institutionId) {
        return template.count(query(where("institution_id").is(institutionId)), AccesSupportEntity.class);
    }

    @Override
    public Flux<AccesSupport> pageDemandeur(String demandeurId, PageDemandee page) {
        return template.select(AccesSupportEntity.class)
                .matching(query(where("demandeur_id").is(demandeurId))
                        .sort(Sort.by(Sort.Order.desc("demande_le")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(AccesSupportRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterDemandeur(String demandeurId) {
        return template.count(query(where("demandeur_id").is(demandeurId)), AccesSupportEntity.class);
    }

    @Override
    public Mono<AccesSupport> actif(UUID institutionId, Instant maintenant) {
        return template.select(AccesSupportEntity.class)
                .matching(query(where("institution_id").is(institutionId)
                        .and("etat").is(AccesSupport.Etat.ACCEPTE.name())
                        .and("expire_le").greaterThan(maintenant))
                        .sort(Sort.by(Sort.Order.desc("expire_le")))
                        .limit(1))
                .first()
                .map(AccesSupportRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<AccesSupport> expires(Instant maintenant) {
        return template.select(AccesSupportEntity.class)
                .matching(query(where("etat").is(AccesSupport.Etat.ACCEPTE.name())
                        .and("expire_le").lessThan(maintenant)))
                .all()
                .map(AccesSupportRepositoryAdapter::versDomaine);
    }

    private static AccesSupportEntity versEntite(AccesSupport a) {
        return new AccesSupportEntity(a.id(), a.institutionId(), a.motif(), a.demandeurId(), a.etat().name(),
                a.demandeLe(), a.decideLe(), a.decideurId(), a.expireLe(), a.notesAutorisees(), a.copiesAutorisees());
    }

    private static AccesSupport versDomaine(AccesSupportEntity e) {
        return new AccesSupport(e.id(), e.institutionId(), e.motif(), e.demandeurId(),
                AccesSupport.Etat.valueOf(e.etat()), e.demandeLe(), e.decideLe(), e.decideurId(), e.expireLe(),
                e.notesAutorisees(), e.copiesAutorisees());
    }
}
