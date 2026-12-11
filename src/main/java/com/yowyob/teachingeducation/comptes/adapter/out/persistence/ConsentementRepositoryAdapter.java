package com.yowyob.teachingeducation.comptes.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.comptes.application.port.out.ConsentementRepositoryPort;
import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Chaque requête filtre sur {@code utilisateur_id}. Le doublon (même utilisateur, document et
 * version) est interdit par la contrainte {@code uk_comptes_consentement_version} : deux POST
 * simultanés ne créent qu'une ligne, et le second reçoit le consentement existant.
 */
@Repository
class ConsentementRepositoryAdapter implements ConsentementRepositoryPort {

    private static final Sort PLUS_RECENTS_D_ABORD = Sort.by(Sort.Order.desc("accepte_le"), Sort.Order.asc("id"));

    private final R2dbcEntityTemplate template;

    ConsentementRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria de(String utilisateurId) {
        return where("utilisateur_id").is(utilisateurId);
    }

    @Override
    public Mono<Consentement> trouver(String utilisateurId, DocumentConsentement document, String version) {
        return template.selectOne(query(de(utilisateurId).and("document").is(document.name())
                        .and("version").is(version)), ConsentementEntity.class)
                .map(ConsentementRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Consentement> dernier(String utilisateurId, DocumentConsentement document) {
        return template.select(ConsentementEntity.class)
                .matching(query(de(utilisateurId).and("document").is(document.name()))
                        .sort(PLUS_RECENTS_D_ABORD).limit(1))
                .first()
                .map(ConsentementRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Boolean> inserer(Consentement c) {
        return template.insert(new ConsentementEntity(c.id(), c.utilisateurId(), c.document().name(), c.version(),
                        c.accepteLe()))
                .thenReturn(true)
                .onErrorResume(DuplicateKeyException.class, e -> Mono.just(false));
    }

    @Override
    public Flux<Consentement> page(String utilisateurId, PageDemandee page) {
        return template.select(ConsentementEntity.class)
                .matching(query(de(utilisateurId)).sort(PLUS_RECENTS_D_ABORD)
                        .limit(page.taille()).offset(page.decalage()))
                .all()
                .map(ConsentementRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(String utilisateurId) {
        return template.count(query(de(utilisateurId)), ConsentementEntity.class);
    }

    private static Consentement versDomaine(ConsentementEntity e) {
        return new Consentement(e.id(), e.utilisateurId(), DocumentConsentement.valueOf(e.document()), e.version(),
                e.accepteLe());
    }
}
