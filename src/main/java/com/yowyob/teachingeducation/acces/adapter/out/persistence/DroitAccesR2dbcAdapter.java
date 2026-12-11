package com.yowyob.teachingeducation.acces.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.EtatDroit;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persistance R2DBC des droits d'accès. Seul endroit qui connaît la table {@code acces_droit}. */
@Component
class DroitAccesR2dbcAdapter implements DroitAccesRepositoryPort {

    private static final String INSERTION = """
            INSERT INTO acces_droit (id, utilisateur_id, cible_type, cible_id, institution_id, origine,
                reference_origine, etat, debut, fin, motif_revocation)
            VALUES (:id, :utilisateur, :cibleType, :cibleId, :institution, :origine,
                :reference, :etat, :debut, :fin, :motif)
            ON CONFLICT (utilisateur_id, cible_type, cible_id, origine, reference_origine) DO NOTHING
            """;

    private final R2dbcEntityTemplate template;

    DroitAccesR2dbcAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    /**
     * ON CONFLICT n'échoue pas sur un doublon : la transaction en cours reste utilisable pour relire
     * le droit existant (une exception, elle, ferait refuser toute requête suivante par PostgreSQL).
     */
    @Override
    public Mono<DroitAcces> enregistrer(DroitAcces droit) {
        DatabaseClient.GenericExecuteSpec requete = template.getDatabaseClient().sql(INSERTION)
                .bind("id", droit.id())
                .bind("utilisateur", droit.utilisateurId())
                .bind("cibleType", droit.cibleType().name())
                .bind("cibleId", droit.cibleId())
                .bind("origine", droit.origine().name())
                .bind("reference", droit.referenceOrigine())
                .bind("etat", droit.etat().name())
                .bind("debut", droit.debut());
        requete = droit.institutionId() == null
                ? requete.bindNull("institution", UUID.class)
                : requete.bind("institution", droit.institutionId());
        requete = droit.fin() == null
                ? requete.bindNull("fin", Instant.class)
                : requete.bind("fin", droit.fin());
        requete = droit.motifRevocation() == null
                ? requete.bindNull("motif", String.class)
                : requete.bind("motif", droit.motifRevocation());
        return requete.then().then(Mono.defer(() -> trouverIdempotent(
                droit.utilisateurId(), droit.cibleType(), droit.cibleId(), droit.origine(), droit.referenceOrigine())));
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
    public Flux<DroitAcces> nonRevoquesParReference(OrigineDroit origine, String referenceOrigine) {
        return template.select(
                        query(where("origine").is(origine.name())
                                .and("reference_origine").is(referenceOrigine)
                                .and("etat").not(EtatDroit.REVOQUE.name())),
                        DroitAccesEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Flux<DroitAcces> nonRevoquesDe(String utilisateurId) {
        return template.select(
                        query(where("utilisateur_id").is(utilisateurId).and("etat").not(EtatDroit.REVOQUE.name())),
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
