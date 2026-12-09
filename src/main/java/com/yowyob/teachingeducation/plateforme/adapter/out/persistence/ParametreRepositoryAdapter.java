package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.ParametreRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class ParametreRepositoryAdapter implements ParametreRepositoryPort {

    private final R2dbcEntityTemplate template;

    ParametreRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<ParametrePlateforme> enregistrer(ParametrePlateforme parametre) {
        ParametreEntity entite = versEntite(parametre);
        return template.selectOne(query(where("cle").is(parametre.cle())), ParametreEntity.class)
                .flatMap(existante -> template.update(entite))
                .switchIfEmpty(template.insert(entite))
                .map(ParametreRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<ParametrePlateforme> page(PageDemandee page) {
        return template.select(ParametreEntity.class)
                .matching(query(Criteria.empty())
                        .sort(Sort.by(Sort.Order.asc("cle")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(ParametreRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter() {
        return template.count(query(Criteria.empty()), ParametreEntity.class);
    }

    private static ParametreEntity versEntite(ParametrePlateforme p) {
        return new ParametreEntity(p.cle(), p.valeur(), p.modifieLe());
    }

    private static ParametrePlateforme versDomaine(ParametreEntity e) {
        return new ParametrePlateforme(e.cle(), e.valeur(), e.modifieLe());
    }
}
