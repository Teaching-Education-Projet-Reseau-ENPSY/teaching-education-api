package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.catalogue.application.port.out.PrevisualisationsPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class PrevisualisationsAdapter implements PrevisualisationsPort {

    private final DatabaseClient base;

    PrevisualisationsAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Void> enregistrer(UUID id, String empreinte, UUID coursId, int numero, String creePar, Instant creeLe,
            Instant expireLe) {
        return base.sql("INSERT INTO catalogue_previsualisation (id, empreinte, cours_id, numero, cree_par, cree_le, "
                        + "expire_le) VALUES (:id, :e, :c, :n, :p, :le, :x)")
                .bind("id", id).bind("e", empreinte).bind("c", coursId).bind("n", numero).bind("p", creePar).bind("le", creeLe)
                .bind("x", expireLe).then();
    }

    @Override
    public Mono<Lien> valide(String empreinte, Instant maintenant) {
        return base.sql("SELECT cours_id, numero, expire_le FROM catalogue_previsualisation "
                        + "WHERE empreinte = :e AND expire_le > :m")
                .bind("e", empreinte).bind("m", maintenant)
                .map((row, meta) -> new Lien(row.get("cours_id", UUID.class), row.get("numero", Integer.class),
                        row.get("expire_le", Instant.class)))
                .one();
    }

    @Override
    public Flux<LienActif> actifs(UUID coursId, Instant maintenant) {
        return base.sql("SELECT id, numero, cree_par, cree_le, expire_le FROM catalogue_previsualisation "
                        + "WHERE cours_id = :c AND expire_le > :m ORDER BY cree_le DESC, id")
                .bind("c", coursId).bind("m", maintenant)
                .map((row, meta) -> new LienActif(row.get("id", UUID.class), row.get("numero", Integer.class),
                        row.get("cree_par", String.class), row.get("cree_le", Instant.class),
                        row.get("expire_le", Instant.class)))
                .all();
    }

    @Override
    public Mono<Boolean> supprimer(UUID id, UUID coursId) {
        return base.sql("DELETE FROM catalogue_previsualisation WHERE id = :id AND cours_id = :c")
                .bind("id", id).bind("c", coursId).fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Long> purgerExpires(Instant maintenant) {
        return base.sql("DELETE FROM catalogue_previsualisation WHERE expire_le <= :m")
                .bind("m", maintenant).fetch().rowsUpdated();
    }
}
