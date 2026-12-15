package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.FiltreJournal;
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
    public Flux<ActionJournal> page(FiltreJournal filtre, PageDemandee page) {
        return template.select(JournalEntity.class)
                .matching(query(critere(filtre))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(JournalRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(FiltreJournal filtre) {
        return template.count(query(critere(filtre)), JournalEntity.class);
    }

    private static Criteria critere(FiltreJournal f) {
        Criteria c = Criteria.empty();
        if (f == null) {
            return c;
        }
        if (f.acteurId() != null && !f.acteurId().isBlank()) {
            c = c.and("acteur_id").is(f.acteurId());
        }
        if (f.action() != null && !f.action().isBlank()) {
            c = c.and("action").is(f.action());
        }
        if (f.cibleId() != null && !f.cibleId().isBlank()) {
            c = c.and("cible_id").is(f.cibleId());
        }
        if (f.depuis() != null) {
            c = c.and("cree_le").greaterThanOrEquals(f.depuis());
        }
        if (f.jusqua() != null) {
            c = c.and("cree_le").lessThanOrEquals(f.jusqua());
        }
        return c;
    }

    private static JournalEntity versEntite(ActionJournal a) {
        return new JournalEntity(a.id(), a.acteurId(), a.action(), a.cibleId(), a.detail(), a.adresseIp(), a.creeLe());
    }

    private static ActionJournal versDomaine(JournalEntity e) {
        return new ActionJournal(e.id(), e.acteurId(), e.action(), e.cibleId(), e.detail(), e.adresseIp(), e.creeLe());
    }
}
