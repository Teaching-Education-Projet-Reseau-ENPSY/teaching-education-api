package com.yowyob.teachingeducation.comptes.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.comptes.application.port.out.ExportRepositoryPort;
import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Une seule demande en préparation par utilisateur : index unique partiel
 * {@code ux_comptes_export_en_preparation}, absorbé par {@code ON CONFLICT DO NOTHING} (deux
 * demandes simultanées : la seconde reçoit 409 EXPORT_EN_COURS). Les changements d'état sont
 * conditionnels à l'état attendu.
 */
@Repository
class ExportRepositoryAdapter implements ExportRepositoryPort {

    private static final String EN_PREPARATION = ExportDonnees.Etat.EN_PREPARATION.name();
    private static final String PRET = ExportDonnees.Etat.PRET.name();
    private static final String ECHEC = ExportDonnees.Etat.ECHEC.name();
    private static final String EXPIRE = ExportDonnees.Etat.EXPIRE.name();

    private final R2dbcEntityTemplate template;
    private final DatabaseClient base;

    ExportRepositoryAdapter(R2dbcEntityTemplate template, DatabaseClient base) {
        this.template = template;
        this.base = base;
    }

    @Override
    public Mono<Boolean> inserer(ExportDonnees e) {
        return base.sql("""
                INSERT INTO comptes_export (id, utilisateur_id, etat, demande_le)
                VALUES (:id, :utilisateur, :etat, :demande)
                ON CONFLICT (utilisateur_id) WHERE etat = 'EN_PREPARATION' DO NOTHING""")
                .bind("id", e.id())
                .bind("utilisateur", e.utilisateurId())
                .bind("etat", e.etat().name())
                .bind("demande", e.demandeLe())
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<ExportDonnees> trouver(UUID exportId, String utilisateurId) {
        return template.selectOne(query(where("id").is(exportId).and("utilisateur_id").is(utilisateurId)),
                ExportEntity.class).map(ExportRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<ExportDonnees> page(String utilisateurId, PageDemandee page) {
        return template.select(ExportEntity.class)
                .matching(query(where("utilisateur_id").is(utilisateurId))
                        .sort(Sort.by(Sort.Order.desc("demande_le"), Sort.Order.desc("id")))
                        .offset(page.decalage()).limit(page.taille()))
                .all()
                .map(ExportRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(String utilisateurId) {
        return template.count(query(where("utilisateur_id").is(utilisateurId)), ExportEntity.class);
    }

    @Override
    public Mono<Boolean> marquerPret(ExportDonnees pret) {
        return base.sql("""
                UPDATE comptes_export SET etat = :pret, pret_le = :le, disponible_jusqu_au = :jusquAu,
                    taille_octets = :taille
                WHERE id = :id AND etat = :enPreparation""")
                .bind("pret", PRET)
                .bind("le", pret.pretLe())
                .bind("jusquAu", pret.disponibleJusquAu())
                .bind("taille", pret.tailleOctets())
                .bind("id", pret.id())
                .bind("enPreparation", EN_PREPARATION)
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Boolean> marquerEchec(UUID exportId) {
        return base.sql("UPDATE comptes_export SET etat = :echec WHERE id = :id AND etat = :enPreparation")
                .bind("echec", ECHEC)
                .bind("id", exportId)
                .bind("enPreparation", EN_PREPARATION)
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Boolean> marquerExpire(UUID exportId) {
        return base.sql("UPDATE comptes_export SET etat = :expire WHERE id = :id AND etat <> :expire")
                .bind("expire", EXPIRE)
                .bind("id", exportId)
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Flux<UUID> echus(Instant maintenant, int lot) {
        return template.select(ExportEntity.class)
                .matching(query(where("etat").is(PRET).and("disponible_jusqu_au").lessThanOrEquals(maintenant))
                        .sort(Sort.by("disponible_jusqu_au")).limit(lot))
                .all()
                .map(ExportEntity::id);
    }

    @Override
    public Flux<UUID> preparationsInterrompues(Instant avant, int lot) {
        return template.select(ExportEntity.class)
                .matching(query(where("etat").is(EN_PREPARATION).and("demande_le").lessThan(avant))
                        .sort(Sort.by("demande_le")).limit(lot))
                .all()
                .map(ExportEntity::id);
    }

    @Override
    public Flux<UUID> prets(String utilisateurId) {
        return template.select(ExportEntity.class)
                .matching(query(where("utilisateur_id").is(utilisateurId).and("etat").is(PRET)))
                .all()
                .map(ExportEntity::id);
    }

    @Override
    public Flux<UUID> nonExpires(String utilisateurId) {
        return template.select(ExportEntity.class)
                .matching(query(where("utilisateur_id").is(utilisateurId).and("etat").not(EXPIRE)))
                .all()
                .map(ExportEntity::id);
    }

    private static ExportDonnees versDomaine(ExportEntity e) {
        return new ExportDonnees(e.id(), e.utilisateurId(), ExportDonnees.Etat.valueOf(e.etat()), e.demandeLe(),
                e.pretLe(), e.disponibleJusquAu(), e.tailleOctets());
    }
}
