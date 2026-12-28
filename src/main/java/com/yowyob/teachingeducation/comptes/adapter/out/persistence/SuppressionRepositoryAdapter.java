package com.yowyob.teachingeducation.comptes.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.comptes.application.port.out.SuppressionRepositoryPort;
import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import java.time.Instant;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Insertion par {@code ON CONFLICT DO NOTHING} : un doublon ne lève pas d'erreur, ce qui laisse
 * utilisable la transaction de SuppressionsService (une DuplicateKeyException l'aurait annulée).
 */
@Repository
class SuppressionRepositoryAdapter implements SuppressionRepositoryPort {

    private static final String DIFFEREE = SuppressionCompte.Etat.DIFFEREE.name();
    private static final String EFFECTUEE = SuppressionCompte.Etat.EFFECTUEE.name();

    private final R2dbcEntityTemplate template;
    private final DatabaseClient base;

    SuppressionRepositoryAdapter(R2dbcEntityTemplate template, DatabaseClient base) {
        this.template = template;
        this.base = base;
    }

    @Override
    public Mono<SuppressionCompte> trouver(String utilisateurId) {
        return template.selectOne(query(where("utilisateur_id").is(utilisateurId)), SuppressionEntity.class)
                .map(SuppressionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Boolean> inserer(SuppressionCompte s) {
        DatabaseClient.GenericExecuteSpec requete = base.sql("""
                INSERT INTO comptes_suppression (utilisateur_id, etat, motif, demandee_le, effectuee_le)
                VALUES (:utilisateur, :etat, :motif, :demandee, :effectuee)
                ON CONFLICT (utilisateur_id) DO NOTHING""")
                .bind("utilisateur", s.utilisateurId())
                .bind("etat", s.etat().name())
                .bind("demandee", s.demandeeLe());
        requete = s.motif() == null ? requete.bindNull("motif", String.class) : requete.bind("motif", s.motif().name());
        requete = s.effectueeLe() == null
                ? requete.bindNull("effectuee", Instant.class)
                : requete.bind("effectuee", s.effectueeLe());
        return requete.fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Boolean> marquerEffectuee(String utilisateurId, Instant effectueeLe) {
        return base.sql("""
                UPDATE comptes_suppression SET etat = :effectuee, effectuee_le = :le
                WHERE utilisateur_id = :utilisateur AND etat = :differee""")
                .bind("effectuee", EFFECTUEE)
                .bind("le", effectueeLe)
                .bind("utilisateur", utilisateurId)
                .bind("differee", DIFFEREE)
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Flux<String> differees(int lot) {
        return template.select(SuppressionEntity.class)
                .matching(query(where("etat").is(DIFFEREE)).sort(Sort.by("demandee_le")).limit(lot))
                .all()
                .map(SuppressionEntity::utilisateurId);
    }

    @Override
    public Flux<String> aTransmettreAuKernel(int lot) {
        return template.select(SuppressionEntity.class)
                .matching(query(where("etat").is(EFFECTUEE).and("transmise_kernel_le").isNull())
                        .sort(Sort.by("effectuee_le")).limit(lot))
                .all()
                .map(SuppressionEntity::utilisateurId);
    }

    @Override
    public Mono<Boolean> marquerTransmiseAuKernel(String utilisateurId, Instant transmiseLe) {
        return base.sql("""
                UPDATE comptes_suppression SET transmise_kernel_le = :le
                WHERE utilisateur_id = :utilisateur AND etat = :effectuee AND transmise_kernel_le IS NULL""")
                .bind("le", transmiseLe)
                .bind("utilisateur", utilisateurId)
                .bind("effectuee", EFFECTUEE)
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Boolean> estEffectuee(String utilisateurId) {
        return template.exists(query(where("utilisateur_id").is(utilisateurId).and("etat").is(EFFECTUEE)),
                SuppressionEntity.class);
    }

    private static SuppressionCompte versDomaine(SuppressionEntity e) {
        return new SuppressionCompte(e.utilisateurId(), SuppressionCompte.Etat.valueOf(e.etat()),
                e.motif() == null ? null : SuppressionCompte.Motif.valueOf(e.motif()), e.demandeeLe(), e.effectueeLe(),
                e.transmiseKernelLe());
    }
}
