package com.yowyob.teachingeducation.acces.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.EtatDroit;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persistance R2DBC des droits d'accès. Seul endroit qui connaît la table {@code acces_droit}. */
@Component
class DroitAccesR2dbcAdapter implements DroitAccesRepositoryPort {

    private final R2dbcEntityTemplate template;

    DroitAccesR2dbcAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<DroitAcces> enregistrer(DroitAcces droit) {
        return template.insert(versEntite(droit))
                .map(this::versDomaine)
                // Deux demandes simultanées pour le même événement : la seconde retrouve la première.
                .onErrorResume(DuplicateKeyException.class, e -> trouverIdempotent(
                        droit.utilisateurId(), droit.cibleType(), droit.cibleId(), droit.origine(), droit.referenceOrigine()));
    }

    @Override
    public Mono<DroitAcces> trouverIdempotent(
            String utilisateurId, TypeCible cibleType, String cibleId, OrigineDroit origine, String referenceOrigine) {
        return template.selectOne(
                        query(where("utilisateur_id").is(utilisateurId)
                                .and("cible_type").is(cibleType.name())
                                .and("cible_id").is(cibleId)
                                .and("origine").is(origine.name())
                                .and("reference_origine").is(referenceOrigine)),
                        DroitAccesEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Flux<DroitAcces> droitsActifsPourUnite(String utilisateurId, String uniteId, String coursId) {
        Criteria surUnite = where("cible_type").is(TypeCible.UNITE.name()).and("cible_id").is(uniteId);
        Criteria surCours = where("cible_type").is(TypeCible.COURS.name()).and("cible_id").is(coursId);
        return template.select(
                        query(where("utilisateur_id").is(utilisateurId)
                                .and("etat").is(EtatDroit.ACTIF.name())
                                .and(surUnite.or(surCours))),
                        DroitAccesEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Flux<DroitAcces> trouverActifsParReference(OrigineDroit origine, String referenceOrigine) {
        return template.select(
                        query(where("origine").is(origine.name())
                                .and("reference_origine").is(referenceOrigine)
                                .and("etat").is(EtatDroit.ACTIF.name())),
                        DroitAccesEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Flux<DroitAcces> droitsActifsDe(String utilisateurId) {
        return template.select(
                        query(where("utilisateur_id").is(utilisateurId).and("etat").is(EtatDroit.ACTIF.name())),
                        DroitAccesEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Mono<DroitAcces> mettreAJour(DroitAcces droit) {
        return template.update(versEntite(droit)).map(this::versDomaine);
    }

    private DroitAccesEntity versEntite(DroitAcces d) {
        return new DroitAccesEntity(d.id(), d.utilisateurId(), d.cibleType().name(), d.cibleId(), d.institutionId(),
                d.origine().name(), d.referenceOrigine(), d.etat().name(), d.debut(), d.fin(), d.motifRevocation());
    }

    private DroitAcces versDomaine(DroitAccesEntity e) {
        return new DroitAcces(e.id(), e.utilisateurId(), TypeCible.valueOf(e.cibleType()), e.cibleId(),
                e.institutionId(), OrigineDroit.valueOf(e.origine()), e.referenceOrigine(),
                EtatDroit.valueOf(e.etat()), e.debut(), e.fin(), e.motifRevocation());
    }
}
