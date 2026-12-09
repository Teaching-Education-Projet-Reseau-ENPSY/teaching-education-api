package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class JournalRepositoryAdapter implements JournalRepositoryPort {

    private final R2dbcEntityTemplate template;

    JournalRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<ActionJournal> enregistrer(ActionJournal action) {
        return template.insert(versEntite(action)).map(JournalRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<ActionJournal> page(PageDemandee page) {
        return template.select(JournalEntity.class)
                .matching(query(Criteria.empty())
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(JournalRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter() {
        return template.count(query(Criteria.empty()), JournalEntity.class);
    }

    private static JournalEntity versEntite(ActionJournal a) {
        return new JournalEntity(a.id(), a.acteurId(), a.action(), a.cibleId(), a.detail(), a.creeLe());
    }

    private static ActionJournal versDomaine(JournalEntity e) {
        return new ActionJournal(e.id(), e.acteurId(), e.action(), e.cibleId(), e.detail(), e.creeLe());
    }
}
