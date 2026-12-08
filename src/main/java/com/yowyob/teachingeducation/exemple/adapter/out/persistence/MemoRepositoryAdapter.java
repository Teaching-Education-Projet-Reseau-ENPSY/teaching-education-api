package com.yowyob.teachingeducation.exemple.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.exemple.application.port.out.MemoRepositoryPort;
import com.yowyob.teachingeducation.exemple.domain.Memo;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Implémentation R2DBC. On utilise {@link R2dbcEntityTemplate#insert} pour créer : avec un
 * identifiant déjà renseigné, {@code repository.save()} tenterait un UPDATE et échouerait.
 */
@Repository
class MemoRepositoryAdapter implements MemoRepositoryPort {

    private final R2dbcEntityTemplate template;

    MemoRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<Memo> enregistrer(Memo memo) {
        return template.insert(versEntite(memo)).map(MemoRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Memo> trouver(UUID memoId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(memoId)), MemoEntity.class)
                .map(MemoRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Memo> page(UUID institutionId, PageDemandee page) {
        return template.select(MemoEntity.class)
                .matching(query(dans(institutionId))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(MemoRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(UUID institutionId) {
        return template.count(query(dans(institutionId)), MemoEntity.class);
    }

    @Override
    public Mono<Void> supprimer(UUID memoId, UUID institutionId) {
        return template.delete(query(dans(institutionId).and("id").is(memoId)), MemoEntity.class).then();
    }

    private static MemoEntity versEntite(Memo m) {
        return new MemoEntity(m.id(), m.institutionId(), m.titre(), m.contenu(), m.auteurId(), m.creeLe());
    }

    private static Memo versDomaine(MemoEntity e) {
        return new Memo(e.id(), e.institutionId(), e.titre(), e.contenu(), e.auteurId(), e.creeLe());
    }
}
