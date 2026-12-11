package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import io.r2dbc.spi.Readable;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Table {@code vente_paiement}. La clé d'idempotence est unique : un seul paiement par commande. Les
 * transitions d'état sont conditionnelles ({@code WHERE etat IN (...)}) : une confirmation reçue deux
 * fois n'est appliquée qu'une fois.
 */
@Repository
class PaiementRepositoryAdapter implements PaiementRepositoryPort {

    private static final String COLONNES = "id, commande_id, acheteur_id, operateur, numero, montant, devise, etat, "
            + "cle_idempotence, session_id, debit_demande_le, cree_le, confirme_le";

    private final DatabaseClient base;

    PaiementRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Boolean> inserer(Paiement p) {
        DatabaseClient.GenericExecuteSpec requete = base.sql("""
                        INSERT INTO vente_paiement (id, commande_id, acheteur_id, operateur, numero, montant, devise, etat,
                            cle_idempotence, session_id, debit_demande_le, cree_le, confirme_le)
                        VALUES (:id, :commande, :acheteur, :operateur, :numero, :montant, :devise, :etat, :cle, :session,
                            :debit, :cree, :confirme)
                        ON CONFLICT (cle_idempotence) DO NOTHING
                        """)
                .bind("id", p.id())
                .bind("commande", p.commandeId())
                .bind("acheteur", p.acheteurId())
                .bind("operateur", p.operateur().name())
                .bind("montant", Colonnes.montant(p.montant()))
                .bind("devise", p.devise())
                .bind("etat", p.etat().name())
                .bind("cle", p.cleIdempotence())
                .bind("cree", p.creeLe());
        requete = Colonnes.lier(requete, "numero", p.numero(), String.class);
        requete = Colonnes.lier(requete, "session", p.sessionId(), String.class);
        requete = Colonnes.lier(requete, "confirme", p.confirmeLe(), Instant.class);
        requete = Colonnes.lier(requete, "debit", p.debitDemandeLe(), Instant.class);
        return requete.fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Paiement> trouver(UUID paiementId, String acheteurId) {
        return base.sql("SELECT " + COLONNES + " FROM vente_paiement WHERE id = :id AND acheteur_id = :acheteur")
                .bind("id", paiementId)
                .bind("acheteur", acheteurId)
                .map(PaiementRepositoryAdapter::lire)
                .one();
    }

    @Override
    public Mono<Paiement> trouver(UUID paiementId) {
        return base.sql("SELECT " + COLONNES + " FROM vente_paiement WHERE id = :id")
                .bind("id", paiementId)
                .map(PaiementRepositoryAdapter::lire)
                .one();
    }

    @Override
    public Mono<Paiement> parCle(String cleIdempotence) {
        return base.sql("SELECT " + COLONNES + " FROM vente_paiement WHERE cle_idempotence = :cle")
                .bind("cle", cleIdempotence)
                .map(PaiementRepositoryAdapter::lire)
                .one();
    }

    @Override
    public Mono<Void> enregistrerSession(UUID paiementId, String sessionId) {
        return base.sql("UPDATE vente_paiement SET session_id = :session WHERE id = :id AND session_id IS NULL")
                .bind("session", sessionId)
                .bind("id", paiementId)
                .then();
    }

    @Override
    public Mono<Boolean> reserverDemande(UUID paiementId, Instant maintenant, Instant limite) {
        return base.sql("""
                        UPDATE vente_paiement SET demande_le = :maintenant
                        WHERE id = :id AND debit_demande_le IS NULL AND etat IN ('INITIE', 'INCONNU')
                          AND (demande_le IS NULL OR demande_le < :limite)
                        """)
                .bind("maintenant", maintenant)
                .bind("id", paiementId)
                .bind("limite", limite)
                .fetch().rowsUpdated()
                .map(n -> n > 0);
    }

    @Override
    public Mono<Void> libererDemande(UUID paiementId) {
        return base.sql("UPDATE vente_paiement SET demande_le = NULL WHERE id = :id AND debit_demande_le IS NULL")
                .bind("id", paiementId)
                .then();
    }

    @Override
    public Mono<Void> marquerDebitDemande(UUID paiementId, Instant le) {
        return base.sql("UPDATE vente_paiement SET debit_demande_le = :le WHERE id = :id")
                .bind("le", le)
                .bind("id", paiementId)
                .then();
    }

    @Override
    public Mono<Void> marquerVerifie(UUID paiementId, Instant le) {
        return base.sql("UPDATE vente_paiement SET verifie_le = :le WHERE id = :id")
                .bind("le", le)
                .bind("id", paiementId)
                .then();
    }

    @Override
    public Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus) {
        List<String> etats = attendus.stream().map(Enum::name).toList();
        DatabaseClient.GenericExecuteSpec requete = base.sql(
                        "UPDATE vente_paiement SET etat = :etat, confirme_le = :confirme "
                                + "WHERE id = :id AND etat IN (:attendus)")
                .bind("etat", nouveau.etat().name())
                .bind("id", nouveau.id())
                .bind("attendus", etats);
        return Colonnes.lier(requete, "confirme", nouveau.confirmeLe(), Instant.class)
                .fetch().rowsUpdated()
                .map(n -> n > 0);
    }

    @Override
    public Flux<Paiement> aRapprocher(Instant avant, int lot) {
        // Jamais vérifiés d'abord (verifie_le nul), puis les moins récemment vérifiés.
        return base.sql("SELECT " + COLONNES + " FROM vente_paiement WHERE etat IN ('INITIE', 'INCONNU') "
                        + "AND cree_le <= :avant ORDER BY verifie_le ASC NULLS FIRST, cree_le LIMIT :lot")
                .bind("avant", avant)
                .bind("lot", lot)
                .map(PaiementRepositoryAdapter::lire)
                .all();
    }

    @Override
    public Flux<Paiement> parEtat(EtatPaiement etat, PageDemandee page) {
        return base.sql("SELECT " + COLONNES + " FROM vente_paiement WHERE etat = :etat "
                        + "ORDER BY cree_le DESC, id LIMIT :taille OFFSET :decalage")
                .bind("etat", etat.name())
                .bind("taille", page.taille())
                .bind("decalage", page.decalage())
                .map(PaiementRepositoryAdapter::lire)
                .all();
    }

    @Override
    public Mono<Long> compterParEtat(EtatPaiement etat) {
        return base.sql("SELECT count(*) AS n FROM vente_paiement WHERE etat = :etat")
                .bind("etat", etat.name())
                .map(l -> l.get("n", Long.class))
                .one();
    }

    private static Paiement lire(Readable l) {
        return new Paiement(l.get("id", UUID.class), l.get("commande_id", UUID.class), l.get("acheteur_id", String.class),
                Operateur.valueOf(l.get("operateur", String.class)), l.get("numero", String.class),
                Colonnes.montant(l, "montant"), l.get("devise", String.class),
                EtatPaiement.valueOf(l.get("etat", String.class)), l.get("cle_idempotence", String.class),
                l.get("session_id", String.class), Colonnes.instant(l, "debit_demande_le"), Colonnes.instant(l, "cree_le"),
                Colonnes.instant(l, "confirme_le"));
    }
}
