package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.vente.application.port.out.AvoirRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.MouvementAvoir;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Table {@code vente_avoir_mouvement}, en ajout seul. Le solde est toujours recalculé à partir des
 * mouvements. L'index unique {@code uk_vente_avoir_mouvement} rend chaque mouvement idempotent.
 */
@Repository
class AvoirRepositoryAdapter implements AvoirRepositoryPort {

    private final DatabaseClient base;

    AvoirRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    /** Verrou consultatif PostgreSQL, libéré à la fin de la transaction. */
    @Override
    public Mono<Void> verrouiller(String acheteurId) {
        return base.sql("SELECT pg_advisory_xact_lock(hashtext(:cle))::text AS verrou")
                .bind("cle", "vente-avoir:" + acheteurId)
                .map(l -> Boolean.TRUE)
                .all()
                .then();
    }

    @Override
    public Mono<Long> solde(String acheteurId) {
        return base.sql("SELECT COALESCE(SUM(montant), 0) AS solde FROM vente_avoir_mouvement WHERE acheteur_id = :a")
                .bind("a", acheteurId)
                .map(l -> l.get("solde", BigDecimal.class))
                .one()
                .map(BigDecimal::longValueExact)
                .defaultIfEmpty(0L);
    }

    @Override
    public Mono<Boolean> enregistrer(MouvementAvoir m) {
        DatabaseClient.GenericExecuteSpec requete = base.sql("""
                        INSERT INTO vente_avoir_mouvement (id, acheteur_id, montant, commande_id, paiement_id, motif, cree_le)
                        VALUES (:id, :acheteur, :montant, :commande, :paiement, :motif, :le)
                        ON CONFLICT DO NOTHING
                        """)
                .bind("id", m.id())
                .bind("acheteur", m.acheteurId())
                .bind("montant", Colonnes.montant(m.montantSigne()))
                .bind("commande", m.commandeId())
                .bind("motif", m.motif().name())
                .bind("le", m.creeLe());
        return Colonnes.lier(requete, "paiement", m.paiementId(), UUID.class)
                .fetch().rowsUpdated()
                .map(n -> n > 0);
    }
}
