package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.campus.application.port.out.RessourceClasseRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatRessource;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.campus.domain.TypeRessource;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class RessourceClasseRepositoryAdapter implements RessourceClasseRepositoryPort {

    private final R2dbcEntityTemplate template;

    RessourceClasseRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<RessourceClasse> enregistrer(RessourceClasse ressource) {
        return template.insert(versEntite(ressource)).map(RessourceClasseRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<RessourceClasse> mettreAJour(RessourceClasse ressource) {
        return template.update(versEntite(ressource)).map(RessourceClasseRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<RessourceClasse> trouver(UUID ressourceId, UUID classeId, UUID institutionId) {
        return template.selectOne(
                query(dans(institutionId).and("classe_id").is(classeId).and("id").is(ressourceId)),
                RessourceClasseEntity.class)
                .map(RessourceClasseRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<RessourceClasse> page(UUID classeId, UUID institutionId, PageDemandee page) {
        return template.select(RessourceClasseEntity.class)
                .matching(query(dans(institutionId).and("classe_id").is(classeId))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(RessourceClasseRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(UUID classeId, UUID institutionId) {
        return template.count(query(dans(institutionId).and("classe_id").is(classeId)), RessourceClasseEntity.class);
    }

    @Override
    public Flux<RessourceClasse> pageParEtat(UUID classeId, UUID institutionId, EtatRessource etat, PageDemandee page) {
        return template.select(RessourceClasseEntity.class)
                .matching(query(dans(institutionId).and("classe_id").is(classeId).and("etat").is(etat.name()))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(RessourceClasseRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterParEtat(UUID classeId, UUID institutionId, EtatRessource etat) {
        return template.count(
                query(dans(institutionId).and("classe_id").is(classeId).and("etat").is(etat.name())),
                RessourceClasseEntity.class);
    }

    @Override
    public Mono<Void> supprimer(UUID ressourceId, UUID classeId, UUID institutionId) {
        return template.delete(
                query(dans(institutionId).and("classe_id").is(classeId).and("id").is(ressourceId)),
                RessourceClasseEntity.class).then();
    }

    private static RessourceClasseEntity versEntite(RessourceClasse r) {
        return new RessourceClasseEntity(r.id(), r.institutionId(), r.classeId(), r.titre(), r.type().name(), r.etat().name(), r.version(), r.echeance(), r.fichierId(), r.creeLe());
    }

    private static RessourceClasse versDomaine(RessourceClasseEntity e) {
        return new RessourceClasse(e.id(), e.institutionId(), e.classeId(), e.titre(), TypeRessource.valueOf(e.type()), EtatRessource.valueOf(e.etat()), e.version(), e.echeance(), e.fichierId(), e.creeLe());
    }
}