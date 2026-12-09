package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class NotificationRepositoryAdapter implements NotificationRepositoryPort {

    private final R2dbcEntityTemplate template;

    NotificationRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<NotificationMetier> enregistrer(NotificationMetier notification) {
        return template.selectOne(query(where("id").is(notification.id())), NotificationEntity.class)
                .flatMap(existante -> template.update(versEntite(notification)))
                .switchIfEmpty(template.insert(versEntite(notification)))
                .map(NotificationRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<NotificationMetier> trouver(UUID id, String destinataireId) {
        return template.selectOne(query(where("id").is(id).and("destinataire_id").is(destinataireId)),
                NotificationEntity.class).map(NotificationRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<NotificationMetier> page(String destinataireId, PageDemandee page) {
        return template.select(NotificationEntity.class)
                .matching(query(where("destinataire_id").is(destinataireId))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(NotificationRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(String destinataireId) {
        return template.count(query(where("destinataire_id").is(destinataireId)), NotificationEntity.class);
    }

    @Override
    public Mono<Long> compterInstitution(UUID institutionId) {
        return template.count(query(where("institution_id").is(institutionId)), NotificationEntity.class);
    }

    @Override
    public Mono<Long> compterTous() {
        return template.count(query(Criteria.empty()), NotificationEntity.class);
    }

    private static NotificationEntity versEntite(NotificationMetier n) {
        return new NotificationEntity(n.id(), n.destinataireId(), n.institutionId(), n.modele().name(), n.titre(),
                n.corps(), n.kernelDeliveryId(), n.lue(), n.creeLe());
    }

    private static NotificationMetier versDomaine(NotificationEntity e) {
        return new NotificationMetier(e.id(), e.destinataireId(), e.institutionId(),
                ModeleNotification.valueOf(e.modele()), e.titre(), e.corps(), e.kernelDeliveryId(), e.lue(), e.creeLe());
    }
}
