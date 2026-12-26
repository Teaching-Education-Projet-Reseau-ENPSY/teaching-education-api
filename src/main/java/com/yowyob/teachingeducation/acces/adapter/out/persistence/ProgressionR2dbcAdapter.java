package com.yowyob.teachingeducation.acces.adapter.out.persistence;

import com.yowyob.teachingeducation.acces.application.port.out.ProgressionRepositoryPort;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Seul endroit qui connaît {@code acces_progression_element} et {@code acces_telechargement}. */
@Component
class ProgressionR2dbcAdapter implements ProgressionRepositoryPort {

    private final DatabaseClient client;

    ProgressionR2dbcAdapter(DatabaseClient client) {
        this.client = client;
    }

    @Override
    public Mono<Void> noterElements(String utilisateurId, String uniteId, Collection<Integer> elements, Instant vuLe) {
        return Flux.fromIterable(new HashSet<>(elements))
                .concatMap(element -> client.sql("""
                                INSERT INTO acces_progression_element (utilisateur_id, unite_id, element, vu_le)
                                VALUES (:u, :unite, :element, :vu)
                                ON CONFLICT (utilisateur_id, unite_id, element) DO NOTHING
                                """)
                        .bind("u", utilisateurId)
                        .bind("unite", uniteId)
                        .bind("element", element)
                        .bind("vu", vuLe)
                        .fetch().rowsUpdated())
                .then();
    }

    @Override
    public Mono<Void> noterTelechargement(String utilisateurId, String uniteId, Instant accordLe) {
        return client.sql("""
                        INSERT INTO acces_telechargement (utilisateur_id, unite_id, accord_le)
                        VALUES (:u, :unite, :accord)
                        ON CONFLICT (utilisateur_id, unite_id) DO NOTHING
                        """)
                .bind("u", utilisateurId)
                .bind("unite", uniteId)
                .bind("accord", accordLe)
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Etat> lire(String utilisateurId, String uniteId) {
        Mono<Set<Integer>> elements = client.sql("""
                        SELECT element FROM acces_progression_element
                        WHERE utilisateur_id = :u AND unite_id = :unite
                        """)
                .bind("u", utilisateurId)
                .bind("unite", uniteId)
                .map(ligne -> ligne.get("element", Integer.class))
                .all()
                .collect(HashSet::new, Set::add);
        Mono<Boolean> telechargee = client.sql("""
                        SELECT 1 AS ok FROM acces_telechargement WHERE utilisateur_id = :u AND unite_id = :unite
                        """)
                .bind("u", utilisateurId)
                .bind("unite", uniteId)
                .map(ligne -> Boolean.TRUE)
                .one()
                .defaultIfEmpty(Boolean.FALSE);
        return Mono.zip(elements, telechargee).map(t -> new Etat(t.getT1(), t.getT2()));
    }
}
