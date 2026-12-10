package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.PreferenceNotificationPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class PreferenceNotificationAdapter implements PreferenceNotificationPort {

    private final R2dbcEntityTemplate template;

    PreferenceNotificationAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<Boolean> emailActif(String utilisateurId, ModeleNotification modele) {
        return template.selectOne(query(where("utilisateur_id").is(utilisateurId).and("modele").is(modele.name())),
                PreferenceNotificationEntity.class)
                .map(PreferenceNotificationEntity::emailActif)
                .defaultIfEmpty(true);
    }

    @Override
    public Mono<Void> enregistrer(String utilisateurId, ModeleNotification modele, boolean emailActif) {
        String id = utilisateurId + ":" + modele.name();
        PreferenceNotificationEntity e = new PreferenceNotificationEntity(id, utilisateurId, modele.name(), emailActif);
        return template.selectOne(query(where("id").is(id)), PreferenceNotificationEntity.class)
                .flatMap(existante -> template.update(e))
                .switchIfEmpty(template.insert(e))
                .then();
    }

    @Override
    public Flux<Preference> lister(String utilisateurId) {
        return template.select(PreferenceNotificationEntity.class)
                .matching(query(where("utilisateur_id").is(utilisateurId)))
                .all()
                .map(e -> new Preference(ModeleNotification.valueOf(e.modele()), e.emailActif()));
    }
}
