package com.yowyob.teachingeducation.acces.adapter.out.persistence;

import com.yowyob.teachingeducation.acces.application.port.out.RegistreRepositoryPort;
import com.yowyob.teachingeducation.acces.domain.Ecriture;
import com.yowyob.teachingeducation.acces.domain.EvenementComptable;
import com.yowyob.teachingeducation.acces.domain.Sens;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Seul endroit qui connaît {@code acces_ecriture}. Aucune requête UPDATE ni DELETE : ajout seul. */
@Component
class RegistreR2dbcAdapter implements RegistreRepositoryPort {

    private final DatabaseClient client;

    RegistreR2dbcAdapter(DatabaseClient client) {
        this.client = client;
    }

    /**
     * Les écritures sont insérées une à une dans la transaction de l'appelant. La première ligne
     * décide : si sa clé existe déjà, rien n'est écrit (ON CONFLICT), et les suivantes sont sautées.
     */
    @Override
    public Mono<Boolean> ajouter(EvenementComptable evenement) {
        return existe(evenement.cle()).flatMap(deja -> deja
                ? Mono.just(false)
                : Flux.fromIterable(evenement.ecritures()).concatMap(this::inserer).then(Mono.just(true)));
    }

    private Mono<Long> inserer(Ecriture e) {
        DatabaseClient.GenericExecuteSpec requete = client.sql("""
                        INSERT INTO acces_ecriture (id, evenement_cle, ligne, compte, sens, montant, inverse_de, cree_le)
                        VALUES (:id, :cle, :ligne, :compte, :sens, :montant, :inverse, :cree)
                        ON CONFLICT (evenement_cle, ligne) DO NOTHING
                        """)
                .bind("id", e.id())
                .bind("cle", e.evenementCle())
                .bind("ligne", (short) e.ligne())
                .bind("compte", e.compte())
                .bind("sens", e.sens().name())
                .bind("montant", e.montantXaf())
                .bind("cree", e.creeLe());
        requete = e.inverseDe() == null ? requete.bindNull("inverse", UUID.class) : requete.bind("inverse", e.inverseDe());
        return requete.fetch().rowsUpdated();
    }

    @Override
    public Mono<Boolean> existe(String evenementCle) {
        return client.sql("SELECT 1 AS ok FROM acces_ecriture WHERE evenement_cle = :cle LIMIT 1")
                .bind("cle", evenementCle)
                .map(ligne -> Boolean.TRUE)
                .one()
                .defaultIfEmpty(Boolean.FALSE);
    }

    @Override
    public Mono<Long> solde(String compte) {
        return client.sql("""
                        SELECT COALESCE(SUM(CASE WHEN sens = 'CREDIT' THEN montant ELSE -montant END), 0)::bigint AS solde
                        FROM acces_ecriture WHERE compte = :compte
                        """)
                .bind("compte", compte)
                .map(ligne -> ligne.get("solde", Long.class))
                .one();
    }

    @Override
    public Mono<Long> soldeEntre(String compte, Instant du, Instant au) {
        String sql = "SELECT COALESCE(SUM(CASE WHEN sens = 'CREDIT' THEN montant ELSE -montant END), 0)::bigint AS solde "
                + "FROM acces_ecriture WHERE compte = :compte"
                + (du != null ? " AND cree_le >= :du" : "")
                + (au != null ? " AND cree_le < :au" : "");
        DatabaseClient.GenericExecuteSpec requete = client.sql(sql).bind("compte", compte);
        if (du != null) {
            requete = requete.bind("du", du);
        }
        if (au != null) {
            requete = requete.bind("au", au);
        }
        return requete.map(ligne -> ligne.get("solde", Long.class)).one();
    }

    @Override
    public Mono<EvenementComptable> lire(String evenementCle) {
        return client.sql("""
                        SELECT id, ligne, compte, sens, montant, inverse_de, cree_le
                        FROM acces_ecriture WHERE evenement_cle = :cle ORDER BY ligne
                        """)
                .bind("cle", evenementCle)
                .map(l -> new Ecriture(l.get("id", UUID.class), evenementCle, l.get("ligne", Integer.class),
                        l.get("compte", String.class), Sens.valueOf(l.get("sens", String.class)),
                        l.get("montant", Long.class), l.get("cree_le", OffsetDateTime.class).toInstant(),
                        l.get("inverse_de", UUID.class)))
                .all()
                .collectList()
                .filter(lignes -> !lignes.isEmpty())
                .map(lignes -> new EvenementComptable(evenementCle, lignes));
    }

    @Override
    public Mono<Void> verrouiller(String compte) {
        return client.sql("SELECT pg_advisory_xact_lock(hashtext(:compte)) AS v")
                .bind("compte", "acces_ecriture:" + compte)
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Flux<String> evenementsDesequilibres() {
        return client.sql("""
                        SELECT evenement_cle FROM acces_ecriture GROUP BY evenement_cle
                        HAVING SUM(CASE WHEN sens = 'CREDIT' THEN montant ELSE -montant END) <> 0
                        ORDER BY evenement_cle
                        """)
                .map(ligne -> ligne.get("evenement_cle", String.class))
                .all();
    }
}
