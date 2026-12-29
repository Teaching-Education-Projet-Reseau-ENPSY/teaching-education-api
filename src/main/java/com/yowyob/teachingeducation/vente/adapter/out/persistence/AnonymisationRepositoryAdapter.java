package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.vente.application.port.out.AnonymisationRepositoryPort;
import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Anonymisation des tables du module vente pour un compte supprimé, en une transaction. */
@Repository
class AnonymisationRepositoryAdapter implements AnonymisationRepositoryPort {

    private static final List<String> REMPLACEMENTS = List.of(
            "UPDATE vente_commande SET acheteur_id = :alias WHERE acheteur_id = :acheteur",
            "UPDATE vente_paiement_sequestre SET acheteur_id = :alias, portefeuille_acheteur = 'anonyme' "
                    + "WHERE acheteur_id = :acheteur AND portefeuille_acheteur IS NOT NULL",
            "UPDATE vente_paiement_sequestre SET acheteur_id = :alias WHERE acheteur_id = :acheteur",
            "UPDATE vente_facture SET acheteur_id = :alias WHERE acheteur_id = :acheteur");

    private static final List<String> EFFACEMENTS = List.of(
            "DELETE FROM vente_devis WHERE acheteur_id = :acheteur",
            "DELETE FROM vente_reservation WHERE acheteur_id = :acheteur");

    private final DatabaseClient base;
    private final TransactionalOperator transaction;

    AnonymisationRepositoryAdapter(DatabaseClient base, TransactionalOperator transaction) {
        this.base = base;
        this.transaction = transaction;
    }

    @Override
    public Mono<Boolean> reglementEnCours(String acheteurId) {
        return base.sql("""
                        SELECT (EXISTS (SELECT 1 FROM vente_commande WHERE acheteur_id = :a
                                            AND etat IN ('EN_ATTENTE', 'PAIEMENT_EN_COURS'))
                             OR EXISTS (SELECT 1 FROM vente_paiement_sequestre WHERE acheteur_id = :a
                                            AND etat IN ('EN_COURS', 'TENU', 'LIBERATION', 'REMBOURSEMENT')))
                             AS en_cours
                        """)
                .bind("a", acheteurId)
                .map(l -> Boolean.TRUE.equals(l.get("en_cours", Boolean.class)))
                .one()
                .defaultIfEmpty(false);
    }

    @Override
    public Mono<Void> anonymiser(String acheteurId, String alias) {
        Mono<Void> remplacements = Flux.fromIterable(REMPLACEMENTS)
                .concatMap(sql -> base.sql(sql).bind("alias", alias).bind("acheteur", acheteurId).then())
                .then();
        Mono<Void> effacements = Flux.fromIterable(EFFACEMENTS)
                .concatMap(sql -> base.sql(sql).bind("acheteur", acheteurId).then())
                .then();
        return transaction.transactional(effacements.then(remplacements));
    }
}
